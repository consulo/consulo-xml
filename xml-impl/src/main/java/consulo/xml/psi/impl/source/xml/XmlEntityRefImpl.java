/*
 * Copyright 2000-2014 JetBrains s.r.o.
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

import com.intellij.xml.Html5SchemaProvider;
import com.intellij.xml.impl.schema.AnyXmlElementDescriptor;
import com.intellij.xml.util.HtmlUtil;
import com.intellij.xml.util.XmlUtil;
import consulo.annotation.access.RequiredReadAction;
import consulo.application.util.CachedValue;
import consulo.application.util.CachedValueProvider;
import consulo.application.util.CachedValuesManager;
import consulo.application.util.RecursionManager;
import consulo.language.file.FileViewProvider;
import consulo.language.psi.*;
import consulo.language.psi.resolve.PsiElementProcessor;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.util.collection.ArrayUtil;
import consulo.util.dataholder.Key;
import consulo.util.lang.StringUtil;
import consulo.xml.descriptor.XmlElementDescriptor;
import consulo.xml.ide.highlighter.DTDFileType;
import consulo.xml.internal.XmlEntityCache;
import consulo.xml.language.psi.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * @author mike
 */
public class XmlEntityRefImpl extends XmlElementImpl implements XmlEntityRef {
    private static final String GT_ENTITY = "&gt;";
    private static final String QUOT_ENTITY = "&quot;";

    public XmlEntityRefImpl() {
        super(XmlElementType.XML_ENTITY_REF);
    }

    @Override
    @RequiredReadAction
    public XmlEntityDecl resolve(PsiFile targetFile) {
        String text = getText();
        if (text.equals(GT_ENTITY) || text.equals(QUOT_ENTITY)) {
            return null;
        }
        return resolveEntity(this, text, targetFile);
    }

    public static XmlEntityDecl resolveEntity(XmlElement element, String text, PsiFile targetFile) {
        if (targetFile instanceof XmlFile) {
            XmlDocument document = ((XmlFile) targetFile).getDocument();
            if (document != null && document.getUserData(DISABLE_ENTITY_EXPAND) != null) {
                return null;
            }
        }

        String entityName = text.substring(1, text.length() - 1);

        PsiElement targetElement = targetFile != null ? targetFile : element;
        CachedValue<XmlEntityDecl> value;
        synchronized (XmlEntityCache.LOCK) {
            Map<String, CachedValue<XmlEntityDecl>> map = XmlEntityCache.getCachingMap(targetElement);

            value = map.get(entityName);
            PsiFile containingFile = element.getContainingFile();

            if (value == null) {
                PsiManager manager = element.getManager();
                if (manager == null) {
                    return doResolveEntity(targetElement, entityName, containingFile).getValue();
                }
                value = CachedValuesManager.getManager(manager.getProject())
                    .createCachedValue(() -> doResolveEntity(targetElement, entityName, containingFile));


                map.put(entityName, value);
            }
        }
        return value.getValue();
    }

    private static final Key<Boolean> DISABLE_ENTITY_EXPAND = Key.create("disable.entity.expand");

    private static CachedValueProvider.Result<XmlEntityDecl> doResolveEntity(
        final PsiElement targetElement,
        final String entityName,
        final PsiFile contextFile
    ) {
        return RecursionManager.doPreventingRecursion(targetElement, true, new Supplier<CachedValueProvider.Result<XmlEntityDecl>>() {
            @Override
            @RequiredReadAction
            public CachedValueProvider.Result<XmlEntityDecl> get() {
                final List<PsiElement> deps = new ArrayList<>();
                final XmlEntityDecl[] result = {null};

                PsiElementProcessor processor = new PsiElementProcessor() {
                    @Override
                    public boolean execute(PsiElement element) {
                        if (element instanceof XmlDoctype xmlDoctype) {
                            String dtdUri = getDtdForEntity(xmlDoctype);
                            if (dtdUri != null) {
                                XmlFile file = XmlUtil.getContainingFile(element);
                                if (file == null) {
                                    return true;
                                }
                                XmlFile xmlFile = XmlUtil.findNamespace(file, dtdUri);
                                if (xmlFile != null && xmlFile != targetElement) {
                                    deps.add(xmlFile);
                                    if (!XmlUtil.processXmlElements(xmlFile, this, true)) {
                                        return false;
                                    }
                                }
                            }
                            XmlMarkupDecl markupDecl = xmlDoctype.getMarkupDecl();
                            if (markupDecl != null && !XmlUtil.processXmlElements(markupDecl, this, true)) {
                                return false;
                            }
                        }
                        else if (element instanceof XmlEntityDecl entityDecl) {
                            String declName = entityDecl.getName();
                            if (StringUtil.equals(declName, entityName)) {
                                result[0] = entityDecl;
                                return false;
                            }
                        }

                        return true;
                    }
                };
                FileViewProvider provider = targetElement.getContainingFile().getViewProvider();
                deps.add(provider.getPsi(provider.getBaseLanguage()));

                boolean notFound = PsiTreeUtil.processElements(targetElement, processor);
                if (notFound && contextFile != targetElement && contextFile != null && contextFile.isValid()) {
                    notFound = PsiTreeUtil.processElements(contextFile, processor);
                }

                if (notFound // no dtd ref at all
                    && targetElement instanceof XmlFile xmlFile
                    && deps.size() == 1
                    && xmlFile.getFileType() != DTDFileType.INSTANCE) {
                    XmlDocument document = xmlFile.getDocument();
                    XmlTag rootTag = document != null ? document.getRootTag() : null;
                    XmlFile descriptorFile = null;

                    if (HtmlUtil.isHtml5Document(document)) {
                        descriptorFile = XmlUtil.findXmlFile(xmlFile, Html5SchemaProvider.getCharsDtdLocation());
                    }
                    else if (rootTag != null && document.getUserData(DISABLE_ENTITY_EXPAND) == null) {
                        XmlElementDescriptor descriptor = rootTag.getDescriptor();

                        if (descriptor != null && !(descriptor instanceof AnyXmlElementDescriptor)) {
                            PsiElement element = descriptor.getDeclaration();
                            PsiFile containingFile = element != null ? element.getContainingFile() : null;
                            descriptorFile = containingFile instanceof XmlFile containingXmlFile ? containingXmlFile : null;
                        }
                    }
                    if (descriptorFile != null && !descriptorFile.getName().equals(xmlFile.getName() + ".dtd")) {
                        deps.add(descriptorFile);
                        XmlUtil.processXmlElements(descriptorFile, processor, true);
                    }
                }

                return new CachedValueProvider.Result<>(result[0], ArrayUtil.toObjectArray(deps));
            }
        });
    }

    private static String getDtdForEntity(XmlDoctype xmlDoctype) {
        return HtmlUtil.isHtml5Doctype(xmlDoctype) ? Html5SchemaProvider.getCharsDtdLocation() : XmlUtil.getDtdUri(xmlDoctype);
    }

    @Override
    public XmlTag getParentTag() {
        XmlElement parent = (XmlElement) getParent();
        if (parent instanceof XmlTag) {
            return (XmlTag) parent;
        }
        return null;
    }

    @Override
    @RequiredReadAction
    public XmlTagChild getNextSiblingInTag() {
        if (getNextSibling() instanceof XmlTagChild nextSibling) {
            return nextSibling;
        }
        return null;
    }

    @Override
    @RequiredReadAction
    public XmlTagChild getPrevSiblingInTag() {
        if (getPrevSibling() instanceof XmlTagChild prevSibling) {
            return prevSibling;
        }
        return null;
    }

    @Override
    public PsiReference[] getReferences() {
        return ReferenceProvidersRegistry.getReferencesFromProviders(this);
    }

    @Override
    public void accept(PsiElementVisitor visitor) {
        if (visitor instanceof XmlElementVisitor xmlElementVisitor) {
            xmlElementVisitor.visitXmlElement(this);
        }
        else {
            visitor.visitElement(this);
        }
    }

    public static void setNoEntityExpandOutOfDocument(XmlDocument doc, boolean b) {
        if (b) {
            doc.putUserData(DISABLE_ENTITY_EXPAND, Boolean.TRUE);
        }
        else {
            doc.putUserData(DISABLE_ENTITY_EXPAND, null);
        }
    }
}
