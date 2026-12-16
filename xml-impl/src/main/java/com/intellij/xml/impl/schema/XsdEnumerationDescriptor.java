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
package com.intellij.xml.impl.schema;

import com.intellij.xml.impl.XmlEnumerationDescriptor;
import com.intellij.xml.util.XmlUtil;
import consulo.language.psi.PsiElement;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.util.collection.ArrayUtil;
import consulo.util.collection.SmartList;
import consulo.util.lang.ref.SimpleReference;
import consulo.xml.descriptor.xsd.XsdSchemeUtil;
import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlAttributeValue;
import consulo.xml.language.psi.XmlElement;
import consulo.xml.language.psi.XmlTag;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiPredicate;

/**
 * @author Dmitry Avdeev
 * @since 2013-08-22
 */
public abstract class XsdEnumerationDescriptor<T extends XmlElement> extends XmlEnumerationDescriptor<T> {
    private boolean myExhaustiveEnum;

    public abstract XmlTag getDeclaration();

    @Override
    public String getDefaultValue() {
        if (isFixed()) {
            return getDeclaration().getAttributeValue("fixed");
        }

        return getDeclaration().getAttributeValue("default");
    }

    @Override
    public boolean isFixed() {
        return getDeclaration().getAttributeValue("fixed") != null;
    }

    @Override
    public String[] getEnumeratedValues() {
        return getEnumeratedValues(false);
    }

    @Override
    public String[] getValuesForCompletion() {
        return getEnumeratedValues(true);
    }

    private String[] getEnumeratedValues(boolean forCompletion) {
        List<String> list = new SmartList<>();
        processEnumeration(
            null,
            (element, s) -> {
                list.add(s);
                return true;
            },
            forCompletion
        );
        String defaultValue = getDefaultValue();
        if (defaultValue != null) {
            list.add(defaultValue);
        }
        return ArrayUtil.toStringArray(list);
    }

    private boolean processEnumeration(XmlElement context, BiPredicate<PsiElement, String> processor, boolean forCompletion) {
        XmlTag contextTag = context != null ? PsiTreeUtil.getContextOfType(context, XmlTag.class, false) : null;
        XmlElementDescriptorImpl elementDescriptor =
            (XmlElementDescriptorImpl)XmlUtil.findXmlDescriptorByType(getDeclaration(), contextTag);

        if (elementDescriptor != null && elementDescriptor.getType() instanceof ComplexTypeDescriptorImpl typeDescriptor) {
            return processEnumerationImpl(typeDescriptor.getDeclaration(), processor, forCompletion);
        }

        String namespacePrefix = getDeclaration().getNamespacePrefix();
        XmlTag type = getDeclaration().findFirstSubTag(((namespacePrefix.length() > 0) ? namespacePrefix + ":" : "") + "simpleType");

        return type != null && processEnumerationImpl(type, processor, forCompletion);
    }

    private boolean processEnumerationImpl(XmlTag declaration, BiPredicate<PsiElement, String> biPredicate, boolean forCompletion) {
        XmlAttribute name = declaration.getAttribute("name");
        if (name != null && "boolean".equals(name.getValue())) {
            XmlAttributeValue valueElement = name.getValueElement();
            biPredicate.test(valueElement, "true");
            biPredicate.test(valueElement, "false");
            if (!forCompletion) {
                biPredicate.test(valueElement, "1");
                biPredicate.test(valueElement, "0");
            }
            myExhaustiveEnum = true;
            return true;
        }
        else {
            SimpleReference<Boolean> found = new SimpleReference<>(Boolean.FALSE);
            myExhaustiveEnum = XsdSchemeUtil.processEnumerationValues(declaration, tag -> {
                found.set(Boolean.TRUE);
                XmlAttribute valueAttr = tag.getAttribute("value");
                return valueAttr == null || biPredicate.test(tag, valueAttr.getValue());
            });
            return found.get();
        }
    }

    @Override
    public PsiElement getValueDeclaration(XmlElement attributeValue, String value) {
        PsiElement declaration = super.getValueDeclaration(attributeValue, value);
        if (declaration == null && !myExhaustiveEnum) {
            return getDeclaration();
        }
        return declaration;
    }

    @Override
    public boolean isEnumerated(@Nullable XmlElement context) {
        return processEnumeration(context, (e, s) -> true, false);
    }

    @Override
    public PsiElement getEnumeratedValueDeclaration(XmlElement xmlElement, String value) {
        SimpleReference<PsiElement> result = new SimpleReference<>();
        processEnumeration(getDeclaration(), (element, s) -> {
            if (value.equals(s)) {
                result.set(element);
                return false;
            }
            return true;
        }, false);
        return result.get();
    }

    @Override
    protected PsiElement getDefaultValueDeclaration() {
        return getDeclaration();
    }
}
