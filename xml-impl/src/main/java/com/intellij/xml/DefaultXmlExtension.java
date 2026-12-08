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
package com.intellij.xml;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


import consulo.document.util.TextRange;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;

import consulo.xml.descriptor.XmlElementDescriptor;
import consulo.xml.descriptor.XmlNSDescriptor;
import consulo.xml.descriptor.XmlSchemaProvider;
import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlDocument;
import consulo.xml.language.psi.XmlFile;
import consulo.xml.language.psi.XmlTag;
import org.jspecify.annotations.Nullable;

import consulo.logging.Logger;
import consulo.xml.psi.impl.source.xml.SchemaPrefix;
import consulo.xml.psi.impl.source.xml.TagNameVariantCollector;
import com.intellij.xml.util.XmlUtil;

/**
 * @author Dmitry Avdeev
 */
public class DefaultXmlExtension extends XmlExtension {
    public static final XmlExtension DEFAULT_EXTENSION = new DefaultXmlExtension();

    @Override
    public boolean isAvailable(PsiFile file) {
        return true;
    }

    @Override
    public List<TagInfo> getAvailableTagNames(XmlFile file, XmlTag context) {

        Set<String> namespaces = new HashSet<>(Arrays.asList(context.knownNamespaces()));
        List<XmlSchemaProvider> providers = XmlSchemaProvider.getAvailableProviders(file);
        for (XmlSchemaProvider provider : providers) {
            namespaces.addAll(provider.getAvailableNamespaces(file, null));
        }
        List<String> nsInfo = new ArrayList<>();
        List<XmlElementDescriptor> descriptors = TagNameVariantCollector.getTagDescriptors(context, namespaces, nsInfo);
        List<TagInfo> set = new ArrayList<>();
        for (int i = 0; i < descriptors.size(); i++) {
            final XmlElementDescriptor descriptor = descriptors.get(i);
            String qualifiedName = descriptor.getName(context);
            LOG.assertTrue(qualifiedName != null, descriptor + " returned null name");
            int pos = qualifiedName.indexOf(':');
            final String name = pos >= 0 ? qualifiedName.substring(pos + 1) : qualifiedName;
            set.add(new TagInfo(name, nsInfo.get(i)) {
                @Nullable
                @Override
                public PsiElement getDeclaration() {
                    return descriptor.getDeclaration();
                }
            });
        }
        return set;
    }

    public static Set<String> filterNamespaces(Set<String> namespaces, String tagName, XmlFile context) {
        if (tagName == null) {
            return namespaces;
        }
        HashSet<String> set = new HashSet<>();
        for (String namespace : namespaces) {
            XmlFile xmlFile = XmlUtil.findNamespace(context, namespace);
            if (xmlFile != null) {
                XmlDocument document = xmlFile.getDocument();
                assert document != null;
                XmlNSDescriptor nsDescriptor = (XmlNSDescriptor)document.getMetaData();
                assert nsDescriptor != null;
                XmlElementDescriptor[] elementDescriptors = nsDescriptor.getRootElementsDescriptors(document);
                for (XmlElementDescriptor elementDescriptor : elementDescriptors) {
                    LOG.assertTrue(elementDescriptor != null, "Null returned from " + nsDescriptor);
                    if (hasTag(elementDescriptor, tagName, new HashSet<>())) {
                        set.add(namespace);
                        break;
                    }
                }
            }
        }
        return set;
    }

    private static boolean hasTag(XmlElementDescriptor elementDescriptor, String tagName, Set<XmlElementDescriptor> visited) {
        String name = elementDescriptor.getDefaultName();
        if (name == null) {
            LOG.error(elementDescriptor + " returned null as default name");
            return false;
        }
        if (name.equals(tagName)) {
            return true;
        }
        for (XmlElementDescriptor descriptor : elementDescriptor.getElementsDescriptors(null)) {
            if (!visited.contains(elementDescriptor)) {
                visited.add(elementDescriptor);
                if (hasTag(descriptor, tagName, visited)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public SchemaPrefix getPrefixDeclaration(XmlTag context, String namespacePrefix) {
        String nsDeclarationAttrName = null;
        for (XmlTag t = context; t != null; t = t.getParentTag()) {
            if (t.hasNamespaceDeclarations()) {
                if (nsDeclarationAttrName == null) {
                    nsDeclarationAttrName = namespacePrefix.length() > 0 ? "xmlns:" + namespacePrefix : "xmlns";
                }
                XmlAttribute attribute = t.getAttribute(nsDeclarationAttrName);
                if (attribute != null) {
                    String attrPrefix = attribute.getNamespacePrefix();
                    TextRange textRange = TextRange.from(attrPrefix.length() + 1, namespacePrefix.length());
                    return new SchemaPrefix(attribute, textRange, namespacePrefix);
                }
            }
        }
        return null;
    }

    private final static Logger LOG = Logger.getInstance(DefaultXmlExtension.class);
}
