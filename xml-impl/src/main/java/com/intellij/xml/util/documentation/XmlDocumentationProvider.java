/*
 * Copyright 2000-2009 JetBrains s.r.o.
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
package com.intellij.xml.util.documentation;

import consulo.annotation.access.RequiredReadAction;
import consulo.util.lang.ref.SimpleReference;
import consulo.util.lang.xml.XmlStringUtil;
import consulo.xml.descriptor.XmlAttributeDescriptor;
import consulo.xml.descriptor.XmlElementDescriptor;
import consulo.xml.descriptor.XmlNSDescriptor;
import com.intellij.xml.impl.schema.*;
import com.intellij.xml.util.XmlUtil;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.ast.IElementType;
import consulo.language.editor.documentation.LanguageDocumentationProvider;
import consulo.language.file.FileViewProvider;
import consulo.language.psi.*;
import consulo.language.psi.resolve.PsiElementProcessor;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.language.template.TemplateLanguageFileViewProvider;
import consulo.language.util.IncorrectOperationException;
import consulo.logging.Logger;
import consulo.util.dataholder.Key;
import consulo.util.lang.StringUtil;
import consulo.xml.descriptor.xsd.XsdSchemeUtil;
import consulo.xml.lang.documentation.DocumentationUtil;
import consulo.xhtml.language.XHTMLLanguage;
import consulo.xml.language.XMLLanguage;
import consulo.xml.language.psi.*;
import consulo.xml.language.psi.XmlElementFactory;
import consulo.xml.localize.XmlLocalize;
import consulo.html.language.psi.HtmlTag;
import consulo.xml.psi.impl.source.xml.SchemaPrefix;

import consulo.xml.descriptor.xsd.TypeDescriptor;
import org.jspecify.annotations.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * @author maxim
 */
@ExtensionImpl(id = "xml")
public class XmlDocumentationProvider implements LanguageDocumentationProvider {
    private static final Key<XmlElementDescriptor> DESCRIPTOR_KEY = Key.create("Original element");

    private static final Logger LOG = Logger.getInstance(XmlDocumentationProvider.class);

    private static final String NAME_ATTR_NAME = "name";
    private static final String BASE_SITEPOINT_URL = "http://reference.sitepoint.com/html/";

    @Nullable
    public String getQuickNavigateInfo(PsiElement element, PsiElement originalElement) {
        return element instanceof SchemaPrefix schemaPrefix ? schemaPrefix.getQuickNavigateInfo() : null;
    }

    @Override
    public Language getLanguage() {
        return XMLLanguage.INSTANCE;
    }

    @Override
    public List<String> getUrlFor(PsiElement element, PsiElement originalElement) {
        if (element instanceof XmlTag tag) {
            MyPsiElementProcessor processor = new MyPsiElementProcessor();
            XmlUtil.processXmlElements(tag, processor, true);

            if (processor.url == null) {
                XmlTag declaration = getComplexOrSimpleTypeDefinition(element, originalElement);

                if (declaration != null) {
                    XmlUtil.processXmlElements(declaration, processor, true);
                }
            }

            return processor.url != null ? Collections.singletonList(processor.url) : null;
        }
        return null;
    }

    @RequiredReadAction
    public String generateDoc(PsiElement element, PsiElement originalElement) {
        if (element instanceof XmlElementDecl) {
            PsiElement curElement = findPreviousComment(element);

            if (curElement != null) {
                return formatDocFromComment(curElement, ((XmlElementDecl)element).getNameElement().getText());
            }
        }
        else if (element instanceof XmlTag tag) {
            MyPsiElementProcessor processor = new MyPsiElementProcessor();
            String name = tag.getAttributeValue(NAME_ATTR_NAME);
            String typeName = null;

            if (originalElement != null && originalElement.getParent() instanceof XmlAttributeValue) {
                XmlAttributeValue value = (XmlAttributeValue)originalElement.getParent();
                String toSearch = value.getValue();
                XmlTag enumerationTag;

                if (XsdSchemeUtil.ENUMERATION_TAG_NAME.equals(tag.getLocalName())) {
                    enumerationTag = tag;
                    name = enumerationTag.getAttributeValue(XsdSchemeUtil.VALUE_ATTR_NAME);
                }
                else {
                    enumerationTag = findEnumerationValue(toSearch, tag);
                    name = toSearch;
                }

                if (enumerationTag != null) {
                    XmlUtil.processXmlElements(enumerationTag, processor, true);

                    if (processor.result != null) {
                        typeName = XmlLocalize.xmlJavadocEnumerationValueMessage().get();
                    }
                }
            }

            if (processor.result == null) {
                XmlUtil.processXmlElements(tag, processor, true);
            }

            if (processor.result == null) {
                XmlTag declaration = getComplexOrSimpleTypeDefinition(element, originalElement);

                if (declaration != null) {
                    XmlUtil.processXmlElements(declaration, processor, true);
                    name = declaration.getAttributeValue(NAME_ATTR_NAME);
                    typeName = XmlLocalize.xmlJavadocComplexTypeMessage().get();
                }
            }
            if (processor.result == null) {
                PsiElement comment = findPreviousComment(element);
                if (comment != null) {
                    return formatDocFromComment(comment, ((XmlTag)element).getName());
                }
            }

            String doc = generateDoc(processor.result, name, typeName, processor.version);
            if (doc != null && originalElement != null) {
                doc += generateHtmlAdditionalDocTemplate(originalElement);
            }
            return doc;

        }
        else if (element instanceof XmlAttributeDecl attributeDecl) {
            // Check for comment before attlist, it should not be right after previous declaration
            PsiElement parent = element.getParent();
            PsiElement previousComment = findPreviousComment(parent);
            String referenceName = attributeDecl.getNameElement().getText();

            if (previousComment instanceof PsiComment) {
                PsiElement prevSibling = previousComment.getPrevSibling();

                if (prevSibling == null
                    || (prevSibling instanceof PsiWhiteSpace && prevSibling.getText().indexOf('\n') >= 0)) {
                    return formatDocFromComment(previousComment, referenceName);
                }
            }

            return findDocRightAfterElement(parent, referenceName);
        }
        else if (element instanceof XmlEntityDecl entityDecl) {
            return findDocRightAfterElement(element, entityDecl.getName());
        }

        return null;
    }

    private static XmlTag findEnumerationValue(String text, XmlTag tag) {
        SimpleReference<XmlTag> enumerationTag = new SimpleReference<>();

        Predicate<XmlTag> processor = xmlTag -> {
            if (text.equals(xmlTag.getAttributeValue(XsdSchemeUtil.VALUE_ATTR_NAME))) {
                enumerationTag.set(xmlTag);
            }
            return true;
        };
        XsdSchemeUtil.processEnumerationValues(tag, processor);

        if (enumerationTag.get() == null) {
            XmlElementDescriptorImpl elementDescriptor = (XmlElementDescriptorImpl)XmlUtil.findXmlDescriptorByType(
                tag,
                null
            );

            TypeDescriptor type = elementDescriptor != null ? elementDescriptor.getType() : null;
            if (type instanceof ComplexTypeDescriptorImpl complexTypeDescriptor) {
                XsdSchemeUtil.processEnumerationValues(complexTypeDescriptor.getDeclaration(), processor);
            }
        }
        return enumerationTag.get();
    }

    static String generateHtmlAdditionalDocTemplate(PsiElement element) {
        StringBuilder buf = new StringBuilder();
        PsiFile containingFile = element.getContainingFile();
        if (containingFile != null) {
            XmlTag tag = PsiTreeUtil.getParentOfType(element, XmlTag.class, false);
            boolean append;
            if (tag instanceof HtmlTag) {
                append = true;
            }
            else {
                FileViewProvider provider = containingFile.getViewProvider();
                Language language;
                if (provider instanceof TemplateLanguageFileViewProvider) {
                    language = ((TemplateLanguageFileViewProvider)provider).getTemplateDataLanguage();
                }
                else {
                    language = provider.getBaseLanguage();
                }

                append = language == XHTMLLanguage.INSTANCE;
            }

            if (tag != null) {
                EntityDescriptor descriptor = HtmlDescriptorsTable.getTagDescriptor(tag.getName());
                if (descriptor != null && append) {
                    buf.append("<br>");
                    buf.append(XmlLocalize.htmlQuickdocAdditionalTemplate(
                        descriptor.getHelpRef(),
                        BASE_SITEPOINT_URL + tag.getName()
                    ).get());
                }
            }
        }

        return buf.toString();
    }

    @RequiredReadAction
    public String findDocRightAfterElement(PsiElement parent, String referenceName) {
        // Check for comment right after the xml attlist decl
        PsiElement uncleElement = parent.getNextSibling();
        if (uncleElement instanceof PsiWhiteSpace && uncleElement.getText().indexOf('\n') == -1) {
            uncleElement = uncleElement.getNextSibling();
        }
        if (uncleElement instanceof PsiComment) {
            return formatDocFromComment(uncleElement, referenceName);
        }
        return null;
    }

    @Nullable
    @RequiredReadAction
    public static PsiElement findPreviousComment(PsiElement element) {
        PsiElement curElement = element;

        while (curElement != null && !(curElement instanceof XmlComment)) {
            curElement = curElement.getPrevSibling();
            if (curElement instanceof XmlText && StringUtil.isEmptyOrSpaces(curElement.getText())) {
                continue;
            }
            if (!(curElement instanceof PsiWhiteSpace)
                && !(curElement instanceof XmlProlog)
                && !(curElement instanceof XmlComment)) {
                curElement = null; // finding comment fails, we found another similar declaration
                break;
            }
        }
        return curElement;
    }

    @RequiredReadAction
    private String formatDocFromComment(PsiElement curElement, String name) {
        String text = curElement.getText();
        text = text.substring("<!--".length(), text.length() - "-->".length()).trim();
        text = escapeDocumentationTextText(text);
        return generateDoc(text, name, null, null);
    }

    private XmlTag getComplexOrSimpleTypeDefinition(PsiElement element, PsiElement originalElement) {
        XmlElementDescriptor descriptor = element.getUserData(DESCRIPTOR_KEY);

        XmlTag contextTag = null;

        XmlAttribute contextAttribute;

        if (descriptor == null && originalElement != null &&
            (contextAttribute = PsiTreeUtil.getParentOfType(originalElement, XmlAttribute.class)) != null) {
            XmlAttributeDescriptor attributeDescriptor = contextAttribute.getDescriptor();

            if (attributeDescriptor instanceof XmlAttributeDescriptorImpl) {
                XmlElementDescriptorImpl elementDescriptor = (XmlElementDescriptorImpl)XmlUtil.findXmlDescriptorByType(
                    (XmlTag)attributeDescriptor.getDeclaration(),
                    contextAttribute.getParent()
                );

                TypeDescriptor type = elementDescriptor != null ? elementDescriptor.getType(contextAttribute) : null;

                if (type instanceof ComplexTypeDescriptorImpl complexTypeDescriptor) {
                    return complexTypeDescriptor.getDeclaration();
                }
            }
        }

        if (descriptor == null && originalElement != null
            && (contextTag = PsiTreeUtil.getParentOfType(originalElement, XmlTag.class)) != null) {
            descriptor = contextTag.getDescriptor();
        }

        if (descriptor instanceof XmlElementDescriptorImpl elementDescriptor
            && elementDescriptor.getType(contextTag) instanceof ComplexTypeDescriptorImpl complexTypeDescriptor) {
            return complexTypeDescriptor.getDeclaration();
        }

        return null;
    }

    protected String generateDoc(String str, String name, String typeName, String version) {
        if (str == null) {
            return null;
        }
        StringBuilder buf = new StringBuilder(str.length() + 20);

        DocumentationUtil.formatEntityName(typeName == null ? XmlLocalize.xmlJavadocTagNameMessage().get() : typeName, name, buf);

        String indent = "  ";
        StringBuilder builder = buf.append(XmlLocalize.xmlJavadocDescriptionMessage()).append(indent).
            append(HtmlDocumentationProvider.NBSP).append(str);
        if (version != null) {
            builder.append(HtmlDocumentationProvider.BR).append(XmlLocalize.xmlJavadocVersionMessage()).append(indent)
                .append(HtmlDocumentationProvider.NBSP).append(version);
        }
        return builder.toString();
    }

    @Override
    public PsiElement getDocumentationElementForLookupItem(PsiManager psiManager, Object object, PsiElement element) {
        PsiElement originalElement = element;
        boolean isAttrCompletion = element instanceof XmlAttribute;

        if (!isAttrCompletion && element instanceof XmlToken token) {
            IElementType tokenType = token.getTokenType();

            if (tokenType == XmlTokenType.XML_EMPTY_ELEMENT_END || tokenType == XmlTokenType.XML_TAG_END) {
                isAttrCompletion = true;
            }
            else if (element.getParent() instanceof XmlAttribute) {
                isAttrCompletion = true;
            }
        }

        element = PsiTreeUtil.getParentOfType(element, XmlTag.class, false);

        if (element instanceof XmlTag tag) {
            XmlElementDescriptor elementDescriptor;

            if (isAttrCompletion && object instanceof String str) {
                elementDescriptor = tag.getDescriptor();

                if (elementDescriptor != null) {
                    XmlAttributeDescriptor attributeDescriptor = elementDescriptor.getAttributeDescriptor(str, tag);
                    if (attributeDescriptor != null) {
                        PsiElement declaration = attributeDescriptor.getDeclaration();
                        if (declaration != null) {
                            return declaration;
                        }
                    }
                }
            }

            if (object == null) {
                return null;
            }
            try {
                StringBuffer tagText = new StringBuffer(object.toString());
                String namespacePrefix = XmlUtil.findPrefixByQualifiedName(object.toString());
                String namespace = tag.getNamespaceByPrefix(namespacePrefix);

                if (namespace != null && namespace.length() > 0) {
                    tagText.append(" xmlns");
                    if (namespacePrefix.length() > 0) {
                        tagText.append(":").append(namespacePrefix);
                    }
                    tagText.append("=\"").append(namespace).append("\"");
                }

                XmlTag tagFromText = XmlElementFactory.getInstance(tag.getProject()).createTagFromText("<" + tagText + "/>");
                XmlElementDescriptor parentDescriptor = tag.getDescriptor();
                elementDescriptor = (parentDescriptor != null) ? parentDescriptor.getElementDescriptor(tagFromText, tag) : null;

                if (elementDescriptor == null) {
                    PsiElement parent = tag.getParent();
                    if (parent instanceof XmlTag parentTag) {
                        parentDescriptor = parentTag.getDescriptor();
                        elementDescriptor =
                            parentDescriptor != null ? parentDescriptor.getElementDescriptor(tagFromText, parentTag) : null;
                    }
                }

                if (elementDescriptor instanceof AnyXmlElementDescriptor) {
                    XmlNSDescriptor nsDescriptor = tag.getNSDescriptor(tag.getNamespaceByPrefix(namespacePrefix), true);
                    elementDescriptor = nsDescriptor != null ? nsDescriptor.getElementDescriptor(tagFromText) : null;
                }

                // The very special case of xml file
                PsiFile containingFile = tag.getContainingFile();
                XmlFile xmlFile = XmlUtil.getContainingFile(tag);
                if (xmlFile != containingFile) {
                    XmlTag rootTag = xmlFile.getDocument().getRootTag();
                    if (rootTag != null) {
                        XmlNSDescriptor nsDescriptor =
                            rootTag.getNSDescriptor(rootTag.getNamespaceByPrefix(namespacePrefix), true);
                        elementDescriptor = (nsDescriptor != null) ? nsDescriptor.getElementDescriptor(tagFromText) : null;
                    }
                }

                if (elementDescriptor != null) {
                    PsiElement declaration = elementDescriptor.getDeclaration();
                    if (declaration != null) {
                        declaration.putUserData(DESCRIPTOR_KEY, elementDescriptor);
                    }
                    return declaration;
                }
            }
            catch (IncorrectOperationException e) {
                LOG.error(e);
            }
        }

        if (object instanceof String name && originalElement != null) {
            PsiElement result = findDeclWithName(name, originalElement);

            if (result == null
                && element instanceof XmlTag
                && originalElement.getParent() instanceof XmlAttributeValue attributeValue
                && attributeValue.getParent() instanceof XmlAttribute attribute) {
                XmlAttributeDescriptor descriptor = attribute.getDescriptor();

                if (descriptor != null && descriptor.getDeclaration() instanceof XmlTag tag) {
                    result = findEnumerationValue(name, tag);
                }
            }
            return result;
        }
        if (object instanceof XmlElementDescriptor descriptor) {
            return descriptor.getDeclaration();
        }
        return null;
    }

    public static PsiElement findDeclWithName(String name, PsiElement element) {
        XmlFile containingXmlFile = XmlUtil.getContainingFile(element);
        XmlTag nearestTag = PsiTreeUtil.getParentOfType(element, XmlTag.class, false);
        XmlFile xmlFile = nearestTag != null ? XmlUtil.findDescriptorFile(nearestTag, containingXmlFile) : containingXmlFile;

        if (xmlFile != null) {
            PsiElement[] result = new PsiElement[1];

            XmlUtil.processXmlElements(
                xmlFile,
                xmlElement -> {
                    if (xmlElement instanceof XmlEntityDecl entityDecl) {
                        if (entityDecl.isInternalReference() && name.equals(entityDecl.getName())) {
                            result[0] = entityDecl;
                            return false;
                        }
                    }
                    else if (xmlElement instanceof XmlElementDecl elementDecl) {
                        if (name.equals(elementDecl.getName())) {
                            result[0] = elementDecl;
                            return false;
                        }
                    }
                    return true;
                },
                true
            );

            return result[0];
        }
        return null;
    }

    @Override
    public PsiElement getDocumentationElementForLink(PsiManager psiManager, String link, PsiElement context) {
        return null;
    }

    private static class MyPsiElementProcessor implements PsiElementProcessor {
        String result;
        String version;
        String url;
        public static final String DOCUMENTATION_ELEMENT_LOCAL_NAME = "documentation";
        private
        static final String CDATA_PREFIX = "<![CDATA[";
        private
        static final String CDATA_SUFFIX = "]]>";

        @Override
        public boolean execute(PsiElement element) {
            if (element instanceof XmlTag tag && DOCUMENTATION_ELEMENT_LOCAL_NAME.equals(tag.getLocalName())) {
                result = tag.getValue().getText().trim();
                boolean withCData = false;

                if (result.startsWith(CDATA_PREFIX)) {
                    result = result.substring(CDATA_PREFIX.length());
                    withCData = true;
                }

                if (result.endsWith(CDATA_SUFFIX)) {
                    result = result.substring(0, result.length() - CDATA_SUFFIX.length());
                }
                result = result.trim();

                if (withCData) {
                    result = escapeDocumentationTextText(result);
                }

                String s = tag.getAttributeValue("source");
                if (s != null) {
                    if (s.startsWith("http:")) {
                        url = s;
                    }
                    else if ("version".equals(s)) {
                        version = result;
                        result = null;
                        return true;
                    }
                }
                return false;
            }
            return true;
        }
    }

    private static String escapeDocumentationTextText(String result) {
        return XmlStringUtil.escapeText(result).replaceAll("\n", "<br>\n");
    }
}
