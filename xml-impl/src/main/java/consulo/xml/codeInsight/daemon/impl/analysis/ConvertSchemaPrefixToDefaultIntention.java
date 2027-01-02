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
package consulo.xml.codeInsight.daemon.impl.analysis;

import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.access.RequiredWriteAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.editor.intention.ElementIntentionTool;
import consulo.language.editor.intention.IntentionContext;
import consulo.language.editor.intention.IntentionExample;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiReference;
import consulo.localize.LocalizeValue;
import consulo.xml.intention.localize.XmlIntentionLocalize;
import consulo.xml.language.XMLLanguage;
import consulo.xml.language.XmlFileType;
import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlAttributeValue;
import consulo.xml.language.psi.XmlRecursiveElementVisitor;
import consulo.xml.language.psi.XmlTag;
import consulo.xml.psi.impl.source.xml.SchemaPrefix;
import consulo.xml.psi.impl.source.xml.SchemaPrefixReference;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * @author Konstantin Bulenkov
 */
@ExtensionImpl
public class ConvertSchemaPrefixToDefaultIntention extends ElementIntentionTool {
    @Override
    public String getId() {
        return "xml.convert.scheme.prefix.to.default";
    }

    @Override
    public LocalizeValue getName() {
        return XmlIntentionLocalize.convertSchemaPrefixToDefaultName();
    }

    @Override
    public Language getLanguage() {
        return XMLLanguage.INSTANCE;
    }

    @Override
    public LocalizeValue[] getGroupPath() {
        return new LocalizeValue[0];
    }

    @Override
    public LocalizeValue getDescription() {
        return XmlIntentionLocalize.convertSchemaPrefixToDefaultDescription();
    }

    @Override
    public List<IntentionExample> getExamples() {
        return List.of(new IntentionExample(
            XmlFileType.INSTANCE,
            XmlIntentionLocalize.convertSchemaPrefixToDefaultBefore(),
            XmlIntentionLocalize.convertSchemaPrefixToDefaultAfter()
        ));
    }

    @Override
    @RequiredWriteAction
    protected void applyFix(IntentionContext context, PsiElement element) {
        XmlAttribute xmlns = getXmlnsDeclaration(element);
        if (xmlns == null) {
            return;
        }
        SchemaPrefixReference prefixRef = null;
        for (PsiReference ref : xmlns.getReferences()) {
            if (ref instanceof SchemaPrefixReference schemaPrefixReference) {
                prefixRef = schemaPrefixReference;
                break;
            }
        }
        if (prefixRef == null) {
            return;
        }

        SchemaPrefix prefix = prefixRef.resolve();
        String ns = prefixRef.getNamespacePrefix();
        List<XmlTag> tags = new ArrayList<>();
        List<XmlAttribute> attrs = new ArrayList<>();
        xmlns.getParent().accept(new XmlRecursiveElementVisitor() {
            @Override
            public void visitXmlTag(XmlTag tag) {
                if (ns.equals(tag.getNamespacePrefix())) {
                    tags.add(tag);
                }
                super.visitXmlTag(tag);
            }

            @Override
            @RequiredReadAction
            public void visitXmlAttributeValue(XmlAttributeValue value) {
                if (value.getValue().startsWith(ns + ":")) {
                    for (PsiReference ref : value.getReferences()) {
                        if (ref instanceof SchemaPrefixReference && ref.isReferenceTo(prefix)) {
                            attrs.add((XmlAttribute)value.getParent());
                        }
                    }
                }
            }
        });

        int index = ns.length() + 1;
        for (XmlTag tag : tags) {
            String s = tag.getName().substring(index);
            if (!s.isEmpty()) {
                tag.setName(s);
            }
        }
        for (XmlAttribute attr : attrs) {
            //noinspection ConstantConditions
            attr.setValue(attr.getValue().substring(index));
        }
        xmlns.setName("xmlns");
    }

    @Override
    @RequiredReadAction
    protected @Nullable LocalizeValue getFixName(IntentionContext context, PsiElement element) {
        return getXmlnsDeclaration(element) == null ? null : getName();
    }

    @Nullable
    @RequiredReadAction
    private static XmlAttribute getXmlnsDeclaration(PsiElement element) {
        PsiElement parent = element.getParent();
        if (parent == null) {
            return null;
        }
        for (PsiReference ref : parent.getReferences()) {
            if (ref instanceof SchemaPrefixReference schemaPrefixReference) {
                PsiElement elem = schemaPrefixReference.resolve();
                if (elem != null
                    && elem.getParent() instanceof XmlAttribute attr
                    && attr.getParent() instanceof XmlTag xmlTag
                    && xmlTag.getAttribute("xmlns") == null) {
                    return attr;
                }
            }
        }
        return null;
    }
}
