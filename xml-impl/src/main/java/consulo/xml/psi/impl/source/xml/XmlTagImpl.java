/*
 * Copyright 2000-2013 JetBrains s.r.o.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package consulo.xml.psi.impl.source.xml;

import consulo.xml.descriptor.XmlAttributeDescriptor;
import consulo.xml.descriptor.XmlElementDescriptor;
import com.intellij.xml.XmlExtension;
import consulo.xml.descriptor.XmlNSDescriptor;
import com.intellij.xml.impl.schema.AnyXmlElementDescriptor;
import com.intellij.xml.impl.schema.XmlNSDescriptorImpl;
import com.intellij.xml.index.XmlNamespaceIndex;
import consulo.xml.language.psi.*;
import consulo.xml.language.psi.util.XmlTagUtil;
import com.intellij.xml.util.XmlUtil;
import consulo.application.progress.ProgressManager;
import consulo.application.util.*;
import consulo.component.util.ModificationTracker;
import consulo.document.util.TextRange;
import consulo.language.ast.ASTNode;
import consulo.language.ast.ChildRoleBase;
import consulo.language.ast.IElementType;
import consulo.language.impl.ast.*;
import consulo.language.pom.event.TreeChangeEvent;
import consulo.language.psi.*;
import consulo.language.psi.meta.MetaDataService;
import consulo.language.psi.meta.PsiMetaData;
import consulo.language.psi.meta.PsiMetaOwner;
import consulo.language.psi.resolve.PsiElementProcessor;
import consulo.language.psi.util.LanguageCachedValueUtil;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.language.util.CharTable;
import consulo.language.util.IncorrectOperationException;
import consulo.language.util.ModuleUtilCore;
import consulo.logging.Logger;
import consulo.module.Module;
import consulo.project.DumbService;
import consulo.project.Project;
import consulo.util.collection.ArrayUtil;
import consulo.util.collection.BidirectionalMap;
import consulo.util.collection.ContainerUtil;
import consulo.util.collection.SmartList;
import consulo.util.dataholder.Key;
import consulo.util.lang.Comparing;
import consulo.util.lang.StringUtil;
import consulo.xml.javaee.ExternalResourceManager;
import consulo.xml.javaee.ExternalResourceManagerEx;
import consulo.xml.javaee.ImplicitNamespaceDescriptorProvider;

import org.jspecify.annotations.Nullable;
import java.util.*;

/**
 * @author Mike
 */

public class XmlTagImpl extends XmlElementImpl implements XmlTag, HintedReferenceHost {
  private static final Logger LOG = Logger.getInstance(XmlTagImpl.class);

  private static final String XML_NS_PREFIX = "xml";
  private static final RecursionGuard<String> ourGuard = RecursionManager.createGuard("xmlTag");
  private static final Key<ParameterizedCachedValue<XmlTag[], XmlTagImpl>> SUBTAGS_KEY = Key.create("subtags");
  private static final ParameterizedCachedValueProvider<XmlTag[], XmlTagImpl> CACHED_VALUE_PROVIDER = new ParameterizedCachedValueProvider<XmlTag[], XmlTagImpl>() {
    @Override
    public CachedValueProvider.Result<XmlTag[]> compute(XmlTagImpl tag) {
      List<XmlTag> result = new ArrayList<>();

      tag.fillSubTags(result);

      int s = result.size();
      XmlTag[] tags = s > 0 ? result.toArray(new XmlTag[s]) : EMPTY;
      return CachedValueProvider.Result.create(tags, PsiModificationTracker.MODIFICATION_COUNT, tag.getContainingFile());
    }
  };
  private static final Comparator<TextRange> RANGE_COMPARATOR = (range1, range2) -> range1.getStartOffset() - range2.getStartOffset();
  private final int myHC = ourHC++;
  private volatile String myName;
  private volatile String myLocalName;
  private volatile XmlAttribute[] myAttributes;
  private volatile TextRange[] myTextElements;
  private volatile Map<String, String> myAttributeValueMap;
  private volatile XmlTagValue myValue;
  private volatile Boolean myHasNamespaceDeclarations;

  public XmlTagImpl() {
    this(XmlElementType.XML_TAG);
  }

  protected XmlTagImpl(IElementType type) {
    super(type);
  }

  @Nullable
  private static XmlNSDescriptor getDtdDescriptor(XmlFile containingFile) {
    XmlDocument document = containingFile.getDocument();
    if (document == null) {
      return null;
    }
    String url = XmlUtil.getDtdUri(document);
    if (url == null) {
      return null;
    }
    return document.getDefaultNSDescriptor(url, true);
  }

  @Nullable
  private static String getNSVersion(String ns, XmlTagImpl xmlTag) {
    String versionValue = xmlTag.getAttributeValue("version");
    if (versionValue != null && xmlTag.getNamespace().equals(ns)) {
      return versionValue;
    }
    return null;
  }

  @Override
  public final int hashCode() {
    return myHC;
  }

  @Override
  public void clearCaches() {
    myName = null;
    myLocalName = null;
    myAttributes = null;
    myTextElements = null;
    myAttributeValueMap = null;
    myHasNamespaceDeclarations = null;
    myValue = null;
    super.clearCaches();
  }

  /**
   * Use {@link #getReferences(PsiReferenceService.Hints)} instead of calling or overriding this method.
   */
  @Deprecated
  @Override
  public final PsiReference[] getReferences() {
    return getReferences(PsiReferenceService.Hints.NO_HINTS);
  }

  @Override
  public boolean shouldAskParentForReferences(PsiReferenceService.Hints hints) {
    return false;
  }

  @Override
  public PsiReference[] getReferences(PsiReferenceService.Hints hints) {
    ProgressManager.checkCanceled();
    ASTNode startTagName = XmlChildRole.START_TAG_NAME_FINDER.findChild(this);
    if (startTagName == null) {
      return PsiReference.EMPTY_ARRAY;
    }
    ASTNode endTagName = XmlChildRole.CLOSING_TAG_NAME_FINDER.findChild(this);
    List<PsiReference> refs = new ArrayList<>();
    String prefix = getNamespacePrefix();

    boolean inStartTag = hints.offsetInElement == null || childContainsOffset(startTagName.getPsi(), hints.offsetInElement);
    if (inStartTag) {
      TagNameReference startTagRef = TagNameReference.createTagNameReference(this, startTagName, true);
      if (startTagRef != null) {
        refs.add(startTagRef);
      }
      if (!prefix.isEmpty()) {
        refs.add(createPrefixReference(startTagName, prefix, startTagRef));
      }
    }
    boolean inEndTag = endTagName != null && (hints.offsetInElement == null || childContainsOffset(endTagName.getPsi(), hints.offsetInElement));
    if (inEndTag) {
      TagNameReference endTagRef = TagNameReference.createTagNameReference(this, endTagName, false);
      if (endTagRef != null) {
        refs.add(endTagRef);
      }
      prefix = XmlUtil.findPrefixByQualifiedName(endTagName.getText());
      if (StringUtil.isNotEmpty(prefix)) {
        refs.add(createPrefixReference(endTagName, prefix, endTagRef));
      }
    }

    if (hints.offsetInElement == null || inStartTag || inEndTag || isInsideXmlText(hints.offsetInElement)) {
      Collections.addAll(refs, ReferenceProvidersRegistry.getReferencesFromProviders(this, hints));
    }

    return refs.toArray(new PsiReference[refs.size()]);
  }

  private static boolean childContainsOffset(PsiElement child, int offsetInTag) {
    return child.getStartOffsetInParent() <= offsetInTag && offsetInTag <= child.getStartOffsetInParent() + child.getTextLength();
  }

  private boolean isInsideXmlText(int offsetInTag) {
    TextRange[] ranges = getValueTextRanges();
    if (ranges.length == 0) {
      return false;
    }
    if (offsetInTag < ranges[0].getStartOffset() || offsetInTag > ranges[ranges.length - 1].getEndOffset()) {
      return false;
    }

    int i = Arrays.binarySearch(ranges, TextRange.from(offsetInTag, 0), RANGE_COMPARATOR);
    return i >= 0 || ranges[-i - 2].containsOffset(offsetInTag);
  }

  private TextRange[] getValueTextRanges() {
    TextRange[] elements = myTextElements;
    if (elements == null) {
      List<TextRange> list = new SmartList<>();
      // don't use getValue().getXmlElements() because it processes includes & entities, and we only need textual AST here
      for (ASTNode child = getFirstChildNode(); child != null; child = child.getTreeNext()) {
        PsiElement psi = child.getPsi();
        if (psi instanceof XmlText) {
          list.add(TextRange.from(psi.getStartOffsetInParent(), psi.getTextLength()));
        }
      }
      myTextElements = elements = list.toArray(new TextRange[list.size()]);
    }
    return elements;
  }

  private SchemaPrefixReference createPrefixReference(ASTNode startTagName, String prefix, TagNameReference tagRef) {
    return new SchemaPrefixReference(this, TextRange.from(startTagName.getStartOffset() - getStartOffset(), prefix.length()), prefix, tagRef);
  }

  @Override
  public XmlNSDescriptor getNSDescriptor(String namespace, boolean strict) {
    XmlTag parentTag = getParentTag();

    if (parentTag == null && namespace.equals(XmlUtil.XHTML_URI)) {
      XmlNSDescriptor descriptor = getDtdDescriptor(XmlUtil.getContainingFile(this));
      if (descriptor != null) {
        return descriptor;
      }
    }

    Map<String, CachedValue<XmlNSDescriptor>> map = getNSDescriptorsMap();
    CachedValue<XmlNSDescriptor> descriptor = map.get(namespace);
    if (descriptor != null) {
      XmlNSDescriptor value = descriptor.getValue();
      if (value != null) {
        return value;
      }
    }

    if (parentTag == null) {
      XmlDocument parentOfType = PsiTreeUtil.getParentOfType(this, XmlDocument.class);
      if (parentOfType == null) {
        return null;
      }
      return parentOfType.getDefaultNSDescriptor(namespace, strict);
    }

    return parentTag.getNSDescriptor(namespace, strict);
  }

  @Override
  public boolean isEmpty() {
    return XmlChildRole.CLOSING_TAG_START_FINDER.findChild(this) == null;
  }

  @Override
  public void collapseIfEmpty() {
    XmlTag[] tags = getSubTags();
    if (tags.length > 0) {
      return;
    }
    ASTNode closingName = XmlChildRole.CLOSING_TAG_NAME_FINDER.findChild(this);
    ASTNode startTagEnd = XmlChildRole.START_TAG_END_FINDER.findChild(this);
    if (closingName == null || startTagEnd == null) {
      return;
    }

    ASTNode closingBracket = closingName.getTreeNext();
    removeRange(startTagEnd, closingBracket);
    LeafElement emptyTagEnd = Factory.createSingleLeafElement(XmlTokenType.XML_EMPTY_ELEMENT_END, "/>", 0, 2, null, getManager());
    replaceChild(closingBracket, emptyTagEnd);
  }

  @Override
  @Nullable
  public String getSubTagText(String qname) {
    XmlTag tag = findFirstSubTag(qname);
    if (tag == null) {
      return null;
    }
    return tag.getValue().getText();
  }

  protected final Map<String, CachedValue<XmlNSDescriptor>> getNSDescriptorsMap() {
    return LanguageCachedValueUtil.getCachedValue(this, () -> CachedValueProvider.Result.create(computeNsDescriptorMap(), PsiModificationTracker.MODIFICATION_COUNT,
        externalResourceModificationTracker()));
  }

  private Map<String, CachedValue<XmlNSDescriptor>> computeNsDescriptorMap() {
    Map<String, CachedValue<XmlNSDescriptor>> map = null;
    // XSD aware attributes processing

    String noNamespaceDeclaration = getAttributeValue("noNamespaceSchemaLocation", XmlUtil.XML_SCHEMA_INSTANCE_URI);
    String schemaLocationDeclaration = getAttributeValue("schemaLocation", XmlUtil.XML_SCHEMA_INSTANCE_URI);

    if (noNamespaceDeclaration != null) {
      map = initializeSchema(XmlUtil.EMPTY_URI, null, noNamespaceDeclaration, null, hasNamespaceDeclarations());
    }
    if (schemaLocationDeclaration != null) {
      StringTokenizer tokenizer = new StringTokenizer(schemaLocationDeclaration);
      while (tokenizer.hasMoreTokens()) {
        String uri = tokenizer.nextToken();
        if (tokenizer.hasMoreTokens()) {
          map = initializeSchema(uri, getNSVersion(uri, this), tokenizer.nextToken(), map, hasNamespaceDeclarations());
        }
      }
    }
    // namespace attributes processing (XSD declaration via ExternalResourceManager)

    if (hasNamespaceDeclarations()) {
      for (XmlAttribute attribute : getAttributes()) {
        if (attribute.isNamespaceDeclaration()) {
          String ns = attribute.getValue();
          if (ns == null) {
            ns = XmlUtil.EMPTY_URI;
          }
          ns = getRealNs(ns);

          if (map == null || !map.containsKey(ns)) {
            map = initializeSchema(ns, getNSVersion(ns, this), getNsLocation(ns), map, true);
          }
        }
      }
    }
    return map == null ? Collections.<String, CachedValue<XmlNSDescriptor>>emptyMap() : map;
  }

  private Map<String, CachedValue<XmlNSDescriptor>> initializeSchema(String namespace,
                                                                     @Nullable String version,
                                                                     String fileLocation,
                                                                     Map<String, CachedValue<XmlNSDescriptor>> map,
                                                                     boolean nsDecl) {
    if (map == null) {
      map = new HashMap<>();
    }

    // We put cached value in any case to cause its value update on e.g. mapping change
    map.put(namespace, CachedValuesManager.getManager(getManager().getProject()).createCachedValue(() ->
    {
      XmlNSDescriptor descriptor = getImplicitNamespaceDescriptor(fileLocation);
      if (descriptor != null) {
        return new CachedValueProvider.Result<>(descriptor, ArrayUtil.append(descriptor.getDependences(), this));
      }

      XmlFile currentFile = retrieveFile(fileLocation, version, namespace, nsDecl);
      if (currentFile == null) {
        XmlDocument document = XmlUtil.getContainingFile(this).getDocument();
        if (document != null) {
          String uri = XmlUtil.getDtdUri(document);
          if (uri != null) {
            XmlFile containingFile = XmlUtil.getContainingFile(document);
            XmlFile xmlFile = XmlUtil.findNamespace(containingFile, uri);
            descriptor = xmlFile == null ? null : (XmlNSDescriptor) xmlFile.getDocument().getMetaData();
          }

          // We want to get fixed xmlns attr from dtd and check its default with requested namespace
          if (descriptor instanceof com.intellij.xml.impl.dtd.XmlNSDescriptorImpl) {
            XmlElementDescriptor elementDescriptor = descriptor.getElementDescriptor(this);
            if (elementDescriptor != null) {
              XmlAttributeDescriptor attributeDescriptor = elementDescriptor.getAttributeDescriptor("xmlns", this);
              if (attributeDescriptor != null && attributeDescriptor.isFixed()) {
                String defaultValue = attributeDescriptor.getDefaultValue();
                if (defaultValue != null && defaultValue.equals(namespace)) {
                  return new CachedValueProvider.Result<>(descriptor, descriptor.getDependences(), this, ExternalResourceManager.getInstance());
                }
              }
            }
          }
        }
      }
      PsiMetaOwner currentOwner = retrieveOwner(currentFile, namespace);
      if (currentOwner != null) {
        descriptor = (XmlNSDescriptor) currentOwner.getMetaData();
        if (descriptor != null) {
          return new CachedValueProvider.Result<>(descriptor, descriptor.getDependences(), this, ExternalResourceManager.getInstance());
        }
      }
      return new CachedValueProvider.Result<>(null, this, currentFile == null ? this : currentFile, ExternalResourceManager.getInstance());
    }, false));

    return map;
  }

  @Nullable
  private XmlNSDescriptor getImplicitNamespaceDescriptor(String ns) {
    PsiFile file = getContainingFile();
    if (file == null) {
      return null;
    }
    Module module = ModuleUtilCore.findModuleForPsiElement(file);
    if (module != null) {
      for (ImplicitNamespaceDescriptorProvider provider : ImplicitNamespaceDescriptorProvider.EP_NAME.getExtensionList()) {
        XmlNSDescriptor nsDescriptor = provider.getNamespaceDescriptor(module, ns, file);
        if (nsDescriptor != null) {
          return nsDescriptor;
        }
      }
    }
    return null;
  }

  @Nullable
  private XmlFile retrieveFile(String fileLocation, String version, String namespace, boolean nsDecl) {
    String targetNs = XmlUtil.getTargetSchemaNsFromTag(this);
    if (fileLocation.equals(targetNs)) {
      return null;
    }

    XmlFile file = XmlUtil.getContainingFile(this);
    PsiFile psiFile = ExternalResourceManager.getInstance().getResourceLocation(fileLocation, file, version);
    if (psiFile instanceof XmlFile) {
      return (XmlFile) psiFile;
    }

    return XmlNamespaceIndex.guessSchema(namespace, nsDecl ? null : myLocalName, version, fileLocation, file);
  }

  @Nullable
  private PsiMetaOwner retrieveOwner(XmlFile file, String namespace) {
    if (file == null) {
      return namespace.equals(XmlUtil.getTargetSchemaNsFromTag(this)) ? this : null;
    }
    return file.getDocument();
  }

  @Override
  public PsiReference getReference() {
    return ArrayUtil.getFirstElement(getReferences(PsiReferenceService.Hints.NO_HINTS));
  }

  @Override
  public XmlElementDescriptor getDescriptor() {
    return LanguageCachedValueUtil.getCachedValue(this, () -> CachedValueProvider.Result.create(computeElementDescriptor(), PsiModificationTracker.MODIFICATION_COUNT,
        externalResourceModificationTracker()));
  }

  private ModificationTracker externalResourceModificationTracker() {
    Project project = getProject();
    ExternalResourceManagerEx manager = ExternalResourceManagerEx.getInstanceEx();
    return () -> manager.getModificationCount(project);
  }

  @Nullable
  protected XmlElementDescriptor computeElementDescriptor() {
    for (XmlElementDescriptorProvider provider : XmlElementDescriptorProvider.EP_NAME.getExtensionList()) {
      XmlElementDescriptor elementDescriptor = provider.getDescriptor(this);
      if (elementDescriptor != null) {
        return elementDescriptor;
      }
    }

    String namespace = getNamespace();
    if (XmlUtil.EMPTY_URI.equals(namespace))    //nonqualified items
    {
      XmlTag parent = getParentTag();
      if (parent != null) {
        XmlElementDescriptor descriptor = parent.getDescriptor();
        if (descriptor != null) {
          XmlElementDescriptor fromParent = descriptor.getElementDescriptor(this, parent);
          if (fromParent != null && !(fromParent instanceof AnyXmlElementDescriptor)) {
            return fromParent;
          }
        }
      }
    }

    XmlElementDescriptor elementDescriptor = null;
    XmlNSDescriptor nsDescriptor = getNSDescriptor(namespace, false);

    if (LOG.isDebugEnabled()) {
      LOG.debug("Descriptor for namespace " + namespace + " is " + (nsDescriptor != null ? nsDescriptor.getClass().getCanonicalName() : "NULL"));
    }

    if (nsDescriptor != null) {
      if (!DumbService.getInstance(getProject()).isDumb() || DumbService.isDumbAware(nsDescriptor)) {
        elementDescriptor = nsDescriptor.getElementDescriptor(this);
      }
    }
    if (elementDescriptor == null) {
      return XmlUtil.findXmlDescriptorByType(this);
    }

    return elementDescriptor;
  }

  @Override
  public int getChildRole(ASTNode child) {
    LOG.assertTrue(child.getTreeParent() == this);
    IElementType i = child.getElementType();
    if (i == XmlTokenType.XML_NAME || i == XmlTokenType.XML_TAG_NAME) {
      return XmlChildRole.XML_TAG_NAME;
    } else if (i == XmlElementType.XML_ATTRIBUTE) {
      return XmlChildRole.XML_ATTRIBUTE;
    } else {
      return ChildRoleBase.NONE;
    }
  }

  @Override
  public String getName() {
    String name = myName;
    if (name == null) {
      ASTNode nameElement = XmlChildRole.START_TAG_NAME_FINDER.findChild(this);
      if (nameElement != null) {
        name = nameElement.getText();
      } else {
        name = "";
      }
      myName = name;
    }
    return name;
  }

  @Override
  public PsiElement setName(String name) throws IncorrectOperationException {
    String oldName = getName();
    XmlTagImpl dummyTag = (XmlTagImpl) XmlElementFactory.getInstance(getProject()).createTagFromText(XmlTagUtil.composeTagText(name, "aa"));
    XmlTagImpl tag = XmlTagImpl.this;
    CharTable charTableByTree = SharedImplUtil.findCharTableByTree(tag);
    ASTNode child = XmlChildRole.START_TAG_NAME_FINDER.findChild(tag);
    LOG.assertTrue(child != null, "It seems '" + name + "' is not a valid tag name");
    TreeElement tagElement = (TreeElement) XmlChildRole.START_TAG_NAME_FINDER.findChild(dummyTag);
    LOG.assertTrue(tagElement != null, "What's wrong with it? '" + name + "'");
    tag.replaceChild(child, ChangeUtil.copyElement(tagElement, charTableByTree));
    ASTNode childByRole = XmlChildRole.CLOSING_TAG_NAME_FINDER.findChild(tag);
    if (childByRole != null) {
      TreeElement treeElement = (TreeElement) XmlChildRole.CLOSING_TAG_NAME_FINDER.findChild(dummyTag);
      if (treeElement != null) {
        tag.replaceChild(childByRole, ChangeUtil.copyElement(treeElement, charTableByTree));
      }
    }
    return this;
  }

  @Override
  public XmlAttribute[] getAttributes() {
    XmlAttribute[] attributes = myAttributes;
    if (attributes == null) {
      myAttributes = attributes = calculateAttributes();
    }
    return attributes;
  }

  private XmlAttribute[] calculateAttributes() {
    final List<XmlAttribute> result = new ArrayList<>(10);
    processChildren(new PsiElementProcessor() {
      @Override
      public boolean execute(PsiElement element) {
        if (element instanceof XmlAttribute) {
          result.add((XmlAttribute) element);
        } else if (element instanceof XmlToken && ((XmlToken) element).getTokenType() == XmlTokenType.XML_TAG_END) {
          return false;
        }
        return true;
      }
    });
    if (result.isEmpty()) {
      return XmlAttribute.EMPTY_ARRAY;
    } else {
      return result.toArray(new XmlAttribute[result.size()]);
    }
  }

  protected void cacheOneAttributeValue(String name, String value, Map<String, String> attributesValueMap) {
    attributesValueMap.put(name, value);
  }

  @Override
  public String getAttributeValue(String qname) {
    Map<String, String> map = myAttributeValueMap;
    if (map == null) {
      map = new HashMap<>();
      for (XmlAttribute attribute : getAttributes()) {
        cacheOneAttributeValue(attribute.getName(), attribute.getValue(), map);
      }
      myAttributeValueMap = map;
    }
    return map.get(qname);
  }

  @Override
  public String getAttributeValue(String _name, String namespace) {
    if (namespace == null) {
      return getAttributeValue(_name);
    }

    XmlTagImpl current = this;
    while (true) {
      BidirectionalMap<String, String> map = current.getNamespaceMap();
      if (map != null) {
        List<String> keysByValue = map.getKeysByValue(namespace);
        if (keysByValue != null && !keysByValue.isEmpty()) {

          for (String prefix : keysByValue) {
            if (prefix != null && !prefix.isEmpty()) {
              String value = getAttributeValue(prefix + ":" + _name);
              if (value != null) {
                return value;
              }
            }
          }
        }
      }

      PsiElement parent = current.getParent();
      if (!(parent instanceof XmlTag)) {
        break;
      }
      current = (XmlTagImpl) parent;
    }

    if (namespace.isEmpty() || getNamespace().equals(namespace)) {
      return getAttributeValue(_name);
    }
    return null;
  }

  @Override
  public XmlTag[] getSubTags() {
    return CachedValuesManager.getManager(getProject()).getParameterizedCachedValue(this, SUBTAGS_KEY, CACHED_VALUE_PROVIDER, false, this);
  }

  protected void fillSubTags(final List<XmlTag> result) {
    processElements(new PsiElementProcessor() {
      @Override
      public boolean execute(PsiElement element) {
        if (element instanceof XmlTag) {
          assert element.isValid();
          result.add((XmlTag) element);
        }
        return true;
      }
    }, this);
  }

  @Override
  public XmlTag[] findSubTags(String name) {
    return findSubTags(name, null);
  }

  @Override
  public XmlTag[] findSubTags(String name, @Nullable String namespace) {
    XmlTag[] subTags = getSubTags();
    List<XmlTag> result = new ArrayList<>();
    for (XmlTag subTag : subTags) {
      if (namespace == null) {
        if (name.equals(subTag.getName())) {
          result.add(subTag);
        }
      } else if (name.equals(subTag.getLocalName()) && namespace.equals(subTag.getNamespace())) {
        result.add(subTag);
      }
    }
    return result.toArray(new XmlTag[result.size()]);
  }

  @Override
  public XmlTag findFirstSubTag(String name) {
    XmlTag[] subTags = findSubTags(name);
    if (subTags.length > 0) {
      return subTags[0];
    }
    return null;
  }

  @Override
  public XmlAttribute getAttribute(String name, String namespace) {
    if (name != null && name.indexOf(':') != -1 || namespace == null || XmlUtil.EMPTY_URI.equals(namespace)) {
      return getAttribute(name);
    }

    String prefix = getPrefixByNamespace(namespace);
    if (prefix == null || prefix.isEmpty()) {
      return null;
    }
    return getAttribute(prefix + ":" + name);
  }

  @Override
  @Nullable
  public XmlAttribute getAttribute(String qname) {
    if (qname == null) {
      return null;
    }
    XmlAttribute[] attributes = getAttributes();

    boolean caseSensitive = isCaseSensitive();

    for (XmlAttribute attribute : attributes) {
      ASTNode child = XmlChildRole.ATTRIBUTE_NAME_FINDER.findChild(attribute.getNode());
      if (child instanceof LeafElement) {
        LeafElement attrNameElement = (LeafElement) child;
        if ((caseSensitive && Comparing.equal(attrNameElement.getChars(), qname) || !caseSensitive && Comparing.equal(attrNameElement.getChars(), qname, false))) {
          return attribute;
        }
      }
    }
    return null;
  }

  public boolean isCaseSensitive() {
    return true;
  }

  @Override
  public String getNamespace() {
    return LanguageCachedValueUtil.getCachedValue(this, () -> CachedValueProvider.Result.create(getNamespaceByPrefix(getNamespacePrefix()), PsiModificationTracker.MODIFICATION_COUNT));
  }

  @Override
  public String getNamespacePrefix() {
    return XmlUtil.findPrefixByQualifiedName(getName());
  }

  @Override
  public String getNamespaceByPrefix(String prefix) {
    BidirectionalMap<String, String> map = getNamespaceMap();
    if (map != null) {
      String ns = map.get(prefix);
      if (ns != null) {
        return ns;
      }
    }
    XmlTag parentTag = getParentTag();
    if (parentTag != null) {
      return parentTag.getNamespaceByPrefix(prefix);
    }
    //The prefix 'xml' is by definition bound to the namespace name http://www.w3.org/XML/1998/namespace. It MAY, but need not, be declared
    if (XML_NS_PREFIX.equals(prefix)) {
      return XmlUtil.XML_NAMESPACE_URI;
    }

    if (!prefix.isEmpty() && !hasNamespaceDeclarations() && getNamespacePrefix().equals(prefix)) {
      // When there is no namespace declarations then qualified names should be just used in dtds
      // this implies that we may have "" namespace prefix ! (see last paragraph in Namespaces in Xml, Section 5)

      String result = ourGuard.doPreventingRecursion("getNsByPrefix", true, () ->
      {
        String nsFromEmptyPrefix = getNamespaceByPrefix("");
        XmlNSDescriptor nsDescriptor = getNSDescriptor(nsFromEmptyPrefix, false);
        XmlElementDescriptor descriptor = nsDescriptor != null ? nsDescriptor.getElementDescriptor(this) : null;
        String nameFromRealDescriptor = descriptor != null && descriptor.getDeclaration() != null && descriptor.getDeclaration().isPhysical() ? descriptor.getName() : "";
        if (nameFromRealDescriptor.equals(getName())) {
          return nsFromEmptyPrefix;
        }
        return XmlUtil.EMPTY_URI;
      });
      if (result != null) {
        return result;
      }
    }
    return XmlUtil.EMPTY_URI;
  }

  @Override
  public String getPrefixByNamespace(String namespace) {
    BidirectionalMap<String, String> map = getNamespaceMap();
    if (map != null) {
      List<String> keysByValue = map.getKeysByValue(namespace);
      String ns = keysByValue == null || keysByValue.isEmpty() ? null : keysByValue.get(0);
      if (ns != null) {
        return ns;
      }
    }
    XmlTag parentTag = getParentTag();
    if (parentTag != null) {
      return parentTag.getPrefixByNamespace(namespace);
    }
    //The prefix 'xml' is by definition bound to the namespace name http://www.w3.org/XML/1998/namespace. It MAY, but need not, be declared
    if (XmlUtil.XML_NAMESPACE_URI.equals(namespace)) {
      return XML_NS_PREFIX;
    }
    return null;
  }

  @Override
  public String[] knownNamespaces() {
    PsiElement parentElement = getParent();
    BidirectionalMap<String, String> map = getNamespaceMap();
    Set<String> known = Collections.emptySet();
    if (map != null) {
      known = new HashSet<>(map.values());
    }
    if (parentElement instanceof XmlTag) {
      if (known.isEmpty()) {
        return ((XmlTag) parentElement).knownNamespaces();
      }
      ContainerUtil.addAll(known, ((XmlTag) parentElement).knownNamespaces());
    } else {
      XmlExtension xmlExtension = XmlExtension.getExtensionByElement(this);
      if (xmlExtension != null) {
        XmlFile xmlFile = xmlExtension.getContainingFile(this);
        if (xmlFile != null) {
          XmlTag rootTag = xmlFile.getRootTag();
          if (rootTag != null && rootTag != this) {
            if (known.isEmpty()) {
              return rootTag.knownNamespaces();
            }
            ContainerUtil.addAll(known, rootTag.knownNamespaces());
          }
        }
      }
    }
    return ArrayUtil.toStringArray(known);
  }

  @Nullable
  private BidirectionalMap<String, String> getNamespaceMap() {
    return LanguageCachedValueUtil.getCachedValue(this, () -> CachedValueProvider.Result.create(computeNamespaceMap(getParent()), PsiModificationTracker.MODIFICATION_COUNT));
  }

  @Nullable
  private BidirectionalMap<String, String> computeNamespaceMap(PsiElement parent) {
    BidirectionalMap<String, String> map = null;
    boolean hasNamespaceDeclarations = hasNamespaceDeclarations();
    if (hasNamespaceDeclarations) {
      map = new BidirectionalMap<>();
      XmlAttribute[] attributes = getAttributes();

      for (XmlAttribute attribute : attributes) {
        if (attribute.isNamespaceDeclaration()) {
          String name = attribute.getName();
          int splitIndex = name.indexOf(':');
          String value = getRealNs(attribute.getValue());

          if (value != null) {
            if (splitIndex < 0) {
              map.put("", value);
            } else {
              map.put(XmlUtil.findLocalNameByQualifiedName(name), value);
            }
          }
        }
      }
    }

    if (parent instanceof XmlDocument) {
      XmlExtension extension = XmlExtension.getExtensionByElement(parent);
      if (extension != null) {
        String[][] namespacesFromDocument = extension.getNamespacesFromDocument((XmlDocument) parent, hasNamespaceDeclarations);
        if (namespacesFromDocument != null) {
          if (map == null) {
            map = new BidirectionalMap<>();
          }
          for (String[] prefix2ns : namespacesFromDocument) {
            map.put(prefix2ns[0], getRealNs(prefix2ns[1]));
          }
        }
      }
    }
    return map;
  }

  private String getNsLocation(String ns) {
    if (XmlUtil.XHTML_URI.equals(ns)) {
      return XmlUtil.getDefaultXhtmlNamespace(getProject());
    }
    if (XmlNSDescriptorImpl.equalsToSchemaName(this, XmlNSDescriptorImpl.SCHEMA_TAG_NAME)) {
      for (XmlTag subTag : getSubTags()) {
        if (XmlNSDescriptorImpl.equalsToSchemaName(subTag, XmlNSDescriptorImpl.IMPORT_TAG_NAME) && ns.equals(subTag.getAttributeValue("namespace"))) {
          String location = subTag.getAttributeValue("schemaLocation");
          if (location != null) {
            return location;
          }
        }
      }
    }
    return XmlUtil.getSchemaLocation(this, ns);
  }

  protected String getRealNs(String value) {
    return value;
  }

  @Override
  public String getLocalName() {
    String localName = myLocalName;
    if (localName == null) {
      String name = getName();
      myLocalName = localName = name.substring(name.indexOf(':') + 1);
    }
    return localName;
  }

  @Override
  public boolean hasNamespaceDeclarations() {
    Boolean result = myHasNamespaceDeclarations;
    if (result == null) {
      myHasNamespaceDeclarations = result = calculateHasNamespaceDeclarations();
    }
    return result;
  }

  private boolean calculateHasNamespaceDeclarations() {
    final boolean[] result = {false};
    processChildren(new PsiElementProcessor() {
      @Override
      public boolean execute(PsiElement element) {
        if (element instanceof XmlAttribute && ((XmlAttribute) element).isNamespaceDeclaration()) {
          result[0] = true;
          return false;
        }
        return !(element instanceof XmlToken) || ((XmlToken) element).getTokenType() != XmlTokenType.XML_TAG_END;
      }
    });
    return result[0];
  }

  @Override
  public Map<String, String> getLocalNamespaceDeclarations() {
    Map<String, String> namespaces = new HashMap<>();
    for (XmlAttribute attribute : getAttributes()) {
      if (!attribute.isNamespaceDeclaration() || attribute.getValue() == null) {
        continue;
      }
      // xmlns -> "", xmlns:a -> a
      String localName = attribute.getLocalName();
      namespaces.put(localName.equals(attribute.getName()) ? "" : localName, attribute.getValue());
    }
    return namespaces;
  }

  @Override
  public XmlAttribute setAttribute(String qname, String value) throws IncorrectOperationException {
    XmlAttribute attribute = getAttribute(qname);

    if (attribute != null) {
      if (value == null) {
        deleteChildInternal(attribute.getNode());
        return null;
      }
      attribute.setValue(value);
      return attribute;
    } else if (value == null) {
      return null;
    } else {
      PsiElement xmlAttribute = add(XmlElementFactory.getInstance(getProject()).createAttribute(qname, value, this));
      while (!(xmlAttribute instanceof XmlAttribute)) {
        xmlAttribute = xmlAttribute.getNextSibling();
      }
      return (XmlAttribute) xmlAttribute;
    }
  }

  @Override
  public XmlAttribute setAttribute(String name, String namespace, String value) throws IncorrectOperationException {
    if (!Comparing.equal(namespace, "")) {
      String prefix = getPrefixByNamespace(namespace);
      if (prefix != null && !prefix.isEmpty()) {
        name = prefix + ":" + name;
      }
    }
    return setAttribute(name, value);
  }

  @Override
  public XmlTag createChildTag(String localName, String namespace, String bodyText, boolean enforceNamespacesDeep) {
    return XmlUtil.createChildTag(this, localName, namespace, bodyText, enforceNamespacesDeep);
  }

  @Override
  public XmlTag addSubTag(XmlTag subTag, boolean first) {
    XmlTagChild[] children = getSubTags();
    if (children.length == 0) {
      children = getValue().getChildren();
    }
    if (children.length == 0) {
      return (XmlTag) add(subTag);
    } else if (first) {
      return (XmlTag) addBefore(subTag, children[0]);
    } else {
      return (XmlTag) addAfter(subTag, ArrayUtil.getLastElement(children));
    }
  }

  @Override
  public XmlTagValue getValue() {
    XmlTagValue tagValue = myValue;
    if (tagValue == null) {
      myValue = tagValue = XmlTagValueImpl.createXmlTagValue(this);
    }
    return tagValue;
  }

  @Override
  public void accept(PsiElementVisitor visitor) {
    if (visitor instanceof XmlElementVisitor) {
      ((XmlElementVisitor) visitor).visitXmlTag(this);
    } else {
      visitor.visitElement(this);
    }
  }

  public String toString() {
    return "XmlTag:" + getName();
  }

  @Override
  public PsiMetaData getMetaData() {
    return MetaDataService.getInstance().getMeta(this);
  }

  @Override
  public TreeElement addInternal(TreeElement first, ASTNode last, ASTNode anchor, Boolean beforeB) {
    TreeElement firstAppended = null;
    boolean before = beforeB == null || beforeB.booleanValue();
    try {
      TreeElement next;
      do {
        next = first.getTreeNext();

        if (firstAppended == null) {
          firstAppended = addInternal(first, anchor, before);
          anchor = firstAppended;
        } else {
          anchor = addInternal(first, anchor, false);
        }
      }
      while (first != last && (first = next) != null);
    } catch (IncorrectOperationException ignored) {
    } finally {
      clearCaches();
    }
    return firstAppended;
  }

  private TreeElement addInternal(TreeElement child, ASTNode anchor, boolean before) throws IncorrectOperationException {
    if (anchor != null && child.getElementType() == XmlElementType.XML_TEXT) {
      XmlText psi = null;
      if (anchor.getPsi() instanceof XmlText) {
        psi = (XmlText) anchor.getPsi();
      } else {
        ASTNode other = before ? anchor.getTreePrev() : anchor.getTreeNext();
        if (other != null && other.getPsi() instanceof XmlText) {
          before = !before;
          psi = (XmlText) other.getPsi();
        }
      }

      if (psi != null) {
        if (before) {
          psi.insertText(((XmlText) child.getPsi()).getValue(), 0);
        } else {
          psi.insertText(((XmlText) child.getPsi()).getValue(), psi.getValue().length());
        }
        return (TreeElement) psi.getNode();
      }
    }
    LOG.assertTrue(child.getPsi() instanceof XmlAttribute || child.getPsi() instanceof XmlTagChild);
    InsertAction action;
    if (child.getElementType() == XmlElementType.XML_ATTRIBUTE) {
      action = new InsertAttributeTransaction(child, anchor, before);
    } else if (anchor == null) {
      action = getBodyInsertTransaction(child);
    } else {
      action = new GenericInsertTransaction(child, anchor, before);
    }
    return action.getFirstInserted();
  }

  protected InsertAction getBodyInsertTransaction(TreeElement child) {
    return new BodyInsertTransaction(child);
  }

  @Override
  public void deleteChildInternal(ASTNode child) {
    if (child.getElementType() == XmlElementType.XML_ATTRIBUTE) {
      XmlTagImpl.super.deleteChildInternal(child);
    } else {
      ASTNode treePrev = child.getTreePrev();
      ASTNode treeNext = child.getTreeNext();
      super.deleteChildInternal(child);
      if (treePrev != null && treeNext != null && treePrev.getElementType() == XmlElementType.XML_TEXT && treeNext.getElementType() == XmlElementType.XML_TEXT) {
        final XmlText prevText = (XmlText) treePrev.getPsi();
        final XmlText nextText = (XmlText) treeNext.getPsi();

        final String newValue = prevText.getValue() + nextText.getValue();

        // merging two XmlText-s should be done in one transaction to preserve smart pointers
        ChangeUtil.prepareAndRunChangeAction(new ChangeUtil.ChangeAction() {
          @Override
          public void makeChange(TreeChangeEvent destinationTreeChange) {
            PsiElement anchor = prevText.getPrevSibling();
            prevText.delete();
            nextText.delete();
            XmlText text = (XmlText) addAfter(XmlElementFactory.getInstance(getProject()).createDisplayText("x"), anchor);
            text.setValue(newValue);
          }
        }, this);

      }
    }
  }

  private ASTNode expandTag() throws IncorrectOperationException {
    ASTNode endTagStart = XmlChildRole.CLOSING_TAG_START_FINDER.findChild(this);
    if (endTagStart == null) {
      XmlTagImpl tagFromText = (XmlTagImpl) XmlElementFactory.getInstance(getProject()).createTagFromText("<" + getName() + "></" + getName() + ">");
      ASTNode startTagStart = XmlChildRole.START_TAG_END_FINDER.findChild(tagFromText);
      endTagStart = XmlChildRole.CLOSING_TAG_START_FINDER.findChild(tagFromText);
      LeafElement emptyTagEnd = (LeafElement) XmlChildRole.EMPTY_TAG_END_FINDER.findChild(this);
      if (emptyTagEnd != null) {
        removeChild(emptyTagEnd);
      }
      addChildren(startTagStart, null, null);
    }
    return endTagStart;
  }

  @Override
  public XmlTag getParentTag() {
    PsiElement parent = getParent();
    if (parent instanceof XmlTag) {
      return (XmlTag) parent;
    }
    return null;
  }

  @Override
  public XmlTagChild getNextSiblingInTag() {
    PsiElement nextSibling = getNextSibling();
    if (nextSibling instanceof XmlTagChild) {
      return (XmlTagChild) nextSibling;
    }
    return null;
  }

  @Override
  public XmlTagChild getPrevSiblingInTag() {
    PsiElement prevSibling = getPrevSibling();
    if (prevSibling instanceof XmlTagChild) {
      return (XmlTagChild) prevSibling;
    }
    return null;
  }

  protected class BodyInsertTransaction implements InsertAction {
    private final TreeElement myChild;

    public BodyInsertTransaction(TreeElement child) {
      myChild = child;
    }

    @Override
    public TreeElement getFirstInserted() {
      ASTNode anchor = expandTag();
      if (myChild.getElementType() == XmlElementType.XML_TAG) {
        // compute where to insert tag according to DTD or XSD
        XmlElementDescriptor parentDescriptor = getDescriptor();
        XmlTag[] subTags = getSubTags();
        PsiElement declaration = parentDescriptor != null ? parentDescriptor.getDeclaration() : null;
        // filtering out generated dtds
        if (declaration != null && declaration.getContainingFile() != null && declaration.getContainingFile().isPhysical() && subTags.length > 0) {
          XmlElementDescriptor[] childElementDescriptors = parentDescriptor.getElementsDescriptors(XmlTagImpl.this);
          int subTagNum = -1;
          for (XmlElementDescriptor childElementDescriptor : childElementDescriptors) {
            String childElementName = childElementDescriptor.getName();
            while (subTagNum < subTags.length - 1 && subTags[subTagNum + 1].getName().equals(childElementName)) {
              subTagNum++;
            }
            if (childElementName.equals(XmlChildRole.START_TAG_NAME_FINDER.findChild(myChild).getText())) {
              // insert child just after anchor
              // insert into the position specified by index
              if (subTagNum >= 0) {
                ASTNode subTag = (ASTNode) subTags[subTagNum];
                if (subTag.getTreeParent() != XmlTagImpl.this) {
                  // in entity
                  XmlEntityRef entityRef = PsiTreeUtil.getParentOfType(subTags[subTagNum], XmlEntityRef.class);
                  throw new IncorrectOperationException("Can't insert subtag to the entity. Entity reference text: " + (entityRef == null ? "" : entityRef.getText()));
                }
                return XmlTagImpl.super.addInternal(myChild, myChild, subTag, Boolean.FALSE);
              } else {
                ASTNode child = XmlChildRole.START_TAG_END_FINDER.findChild(XmlTagImpl.this);
                return XmlTagImpl.super.addInternal(myChild, myChild, child, Boolean.FALSE);
              }
            }
          }
        } else {
          ASTNode child = XmlChildRole.CLOSING_TAG_START_FINDER.findChild(XmlTagImpl.this);
          return XmlTagImpl.super.addInternal(myChild, myChild, child, Boolean.TRUE);
        }
      }
      return XmlTagImpl.super.addInternal(myChild, myChild, anchor, Boolean.TRUE);
    }
  }

  protected class InsertAttributeTransaction implements InsertAction {
    private final TreeElement myChild;
    private final ASTNode myAnchor;
    private final boolean myBefore;

    public InsertAttributeTransaction(TreeElement child, ASTNode anchor, boolean before) {
      myChild = child;
      myAnchor = anchor;
      myBefore = before;
    }

    @Override
    public TreeElement getFirstInserted() {
      TreeElement myFirstInserted;
      String value = ((XmlAttribute) myChild).getValue();
      String name = ((XmlAttribute) myChild).getName();
      if (myAnchor == null) {
        ASTNode startTagEnd = XmlChildRole.START_TAG_END_FINDER.findChild(XmlTagImpl.this);
        if (startTagEnd == null) {
          startTagEnd = XmlChildRole.EMPTY_TAG_END_FINDER.findChild(XmlTagImpl.this);
        }

        if (startTagEnd == null) {
          ASTNode anchor = getLastChildNode();

          while (anchor instanceof PsiWhiteSpace) {
            anchor = anchor.getTreePrev();
          }

          if (anchor instanceof PsiErrorElement) {
            LeafElement token = Factory.createSingleLeafElement(XmlTokenType.XML_EMPTY_ELEMENT_END, "/>", 0, 2, SharedImplUtil.findCharTableByTree(anchor), getManager());
            replaceChild(anchor, token);
            startTagEnd = token;
          }
        }

        if (startTagEnd == null) {
          ASTNode anchor = XmlChildRole.START_TAG_NAME_FINDER.findChild(XmlTagImpl.this);
          myFirstInserted = XmlTagImpl.super.addInternal(myChild, myChild, anchor, Boolean.FALSE);
        } else {
          myFirstInserted = XmlTagImpl.super.addInternal(myChild, myChild, startTagEnd, Boolean.TRUE);
        }
      } else {
        myFirstInserted = XmlTagImpl.super.addInternal(myChild, myChild, myAnchor, Boolean.valueOf(myBefore));
      }
      return myFirstInserted;
    }
  }

  protected class GenericInsertTransaction implements InsertAction {
    private final TreeElement myChild;
    private final ASTNode myAnchor;
    private final boolean myBefore;

    public GenericInsertTransaction(TreeElement child, ASTNode anchor, boolean before) {
      myChild = child;
      myAnchor = anchor;
      myBefore = before;
    }

    @Override
    public TreeElement getFirstInserted() {
      return XmlTagImpl.super.addInternal(myChild, myChild, myAnchor, Boolean.valueOf(myBefore));
    }
  }

  protected interface InsertAction {
    public abstract TreeElement getFirstInserted();
  }
}
