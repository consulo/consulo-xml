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
package com.intellij.html.impl;

import consulo.xml.descriptor.XmlAttributeDescriptor;
import com.intellij.xml.XmlAttributeDescriptorsProvider;
import consulo.xml.descriptor.XmlElementDescriptor;
import com.intellij.xml.XmlExtension;
import com.intellij.xml.impl.schema.AnyXmlElementDescriptor;
import com.intellij.xml.impl.schema.XmlElementDescriptorImpl;
import com.intellij.xml.util.HtmlUtil;
import com.intellij.xml.util.XmlUtil;
import consulo.util.collection.ArrayUtil;

import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlTag;
import org.jspecify.annotations.Nullable;

/**
 * @author Maxim.Mossienko
 */
public class RelaxedHtmlFromSchemaElementDescriptor extends XmlElementDescriptorImpl {
    RelaxedHtmlFromSchemaElementDescriptor(XmlTag tag) {
        super(tag);
    }

    @Override
    public XmlElementDescriptor getElementDescriptor(XmlTag childTag, XmlTag contextTag) {
        XmlElementDescriptor elementDescriptor = super.getElementDescriptor(childTag, contextTag);

        if (elementDescriptor == null) {
            return getRelaxedDescriptor(this, childTag);
        }

        return elementDescriptor;
    }

    @Override
    public XmlElementDescriptor[] getElementsDescriptors(XmlTag context) {
        return ArrayUtil.mergeArrays(super.getElementsDescriptors(context), HtmlUtil.getCustomTagDescriptors(context));
    }

    public static XmlElementDescriptor getRelaxedDescriptor(XmlElementDescriptor base, XmlTag childTag) {
        String namespace = childTag.getNamespace();
        XmlExtension extension = XmlExtension.getExtensionByElement(childTag);
        if (!XmlUtil.XHTML_URI.equals(namespace)
			&& (base.getContentType() != CONTENT_TYPE_EMPTY || (extension != null && extension.isCustomTagAllowed(childTag)) // allow custom
            // tag
        )) {
            return new AnyXmlElementDescriptor(base, childTag.getNSDescriptor(namespace, true));
        }
        return null;
    }

    @Override
    public XmlAttributeDescriptor[] getAttributesDescriptors(XmlTag context) {
        return addAttrDescriptorsForFacelets(context, super.getAttributesDescriptors(context));
    }

    public static XmlAttributeDescriptor[] addAttrDescriptorsForFacelets(XmlTag context, XmlAttributeDescriptor[] descriptors) {
        if (context == null) {
            return descriptors;
        }
        for (XmlAttributeDescriptorsProvider provider : XmlAttributeDescriptorsProvider.EP_NAME.getExtensionList()) {
            descriptors =
                ArrayUtil.mergeArrays(descriptors, provider.getAttributeDescriptors(context), XmlAttributeDescriptor.ARRAY_FACTORY);
        }
        return descriptors;
    }

    @Override
    public XmlAttributeDescriptor getAttributeDescriptor(XmlAttribute attribute) {
        return getAttributeDescriptor(attribute.getName(), attribute.getParent());
    }

    @Override
    public XmlAttributeDescriptor getAttributeDescriptor(String attributeName, XmlTag context) {
        XmlAttributeDescriptor descriptor = super.getAttributeDescriptor(attributeName.toLowerCase(), context);
        if (descriptor != null) {
            return descriptor;
        }

        return getAttributeDescriptorFromFacelets(attributeName, context);
    }

    @Nullable
    public static XmlAttributeDescriptor getAttributeDescriptorFromFacelets(String attributeName, XmlTag context) {
        if (context == null) {
            return null;
        }
        for (XmlAttributeDescriptorsProvider provider : XmlAttributeDescriptorsProvider.EP_NAME.getExtensionList()) {
            XmlAttributeDescriptor descriptor = provider.getAttributeDescriptor(attributeName, context);
            if (descriptor != null) {
                return descriptor;
            }
        }
        return null;
    }

    @Override
    public boolean allowElementsFromNamespace(String namespace, XmlTag context) {
        return true;
    }
}
