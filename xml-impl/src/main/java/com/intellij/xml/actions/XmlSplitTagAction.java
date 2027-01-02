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
package com.intellij.xml.actions;

import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.access.RequiredWriteAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.codeEditor.Editor;
import consulo.document.util.TextRange;
import consulo.html.language.HtmlFileType;
import consulo.html.language.psi.HtmlTag;
import consulo.language.Language;
import consulo.language.editor.FileModificationService;
import consulo.language.editor.intention.IntentionContext;
import consulo.language.editor.intention.IntentionExample;
import consulo.language.editor.intention.SingleFixIntentionTool;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiFileFactory;
import consulo.localize.LocalizeValue;
import consulo.util.lang.StringUtil;
import consulo.xhtml.language.XHTMLLanguage;
import consulo.xml.intention.localize.XmlIntentionLocalize;
import consulo.xml.language.XMLLanguage;
import consulo.xml.language.psi.*;
import consulo.xml.localize.XmlLocalize;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * @author spleaner
 */
@ExtensionImpl
public class XmlSplitTagAction extends SingleFixIntentionTool {
    @Override
    public String getId() {
        return "xml.split.current.tag";
    }

    @Override
    public LocalizeValue getName() {
        return XmlLocalize.xmlSplitTagIntentionAction();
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
        return XmlIntentionLocalize.splitTagDescription();
    }

    @Override
    public List<IntentionExample> getExamples() {
        return List.of(new IntentionExample(
            HtmlFileType.INSTANCE,
            XmlIntentionLocalize.splitTagBefore(),
            XmlIntentionLocalize.splitTagAfter()
        ));
    }

    @Override
    @RequiredReadAction
    protected @Nullable LocalizeValue getFixName(IntentionContext context) {
        if (context.file() instanceof XmlFile) {
            PsiElement psiElement = context.findLeaf();
            if (psiElement != null && psiElement.getParent() instanceof XmlText xmlText && !StringUtil.isEmptyOrSpaces(xmlText.getText())) {
                PsiElement grandParent = xmlText.getParent();
                if (grandParent != null && !isInsideUnsplittableElement(grandParent)) {
                    return getName();
                }
            }
        }

        return null;
    }

    @RequiredReadAction
    private static boolean isInsideUnsplittableElement(PsiElement grandParent) {
        if (!(grandParent instanceof HtmlTag) && grandParent.getContainingFile().getLanguage() != XHTMLLanguage.INSTANCE) {
            return false;
        }

        String name = ((XmlTag) grandParent).getName();
        return "html".equals(name) || "body".equals(name) || "title".equals(name);
    }

    @Override
    @RequiredWriteAction
    protected void applyFix(IntentionContext context) {
        PsiFile file = context.file();
        if (!FileModificationService.getInstance().prepareFileForWrite(file)) {
            return;
        }

        Editor editor = context.editor();
        int offset = context.offset();
        PsiElement psiElement = file.findElementAt(offset);
        if (psiElement != null) {
            PsiElement xmlText = psiElement.getParent();
            TextRange textRange = xmlText.getTextRange();
            int offsetInElement = offset - textRange.getStartOffset();

            if (xmlText.getParent() instanceof XmlTag containingTag) {
                String s = xmlText.getText();
                String first = s.substring(0, offsetInElement);
                String second = s.substring(offsetInElement);

                if (xmlText instanceof XmlTagChild xmlTagChild) {
                    XmlTagChild prev = xmlTagChild.getPrevSiblingInTag();
                    while (prev != null) {
                        first = prev.getText() + first;
                        prev = prev.getPrevSiblingInTag();
                    }

                    XmlTagChild next = xmlTagChild.getNextSiblingInTag();
                    while (next != null) {
                        second += next.getText();
                        next = next.getNextSiblingInTag();
                    }
                }

                String filetext = buildNewText(containingTag, first, second);

                XmlFile xmlFile = (XmlFile) PsiFileFactory.getInstance(context.project())
                    .createFileFromText("dummy.xml", XMLLanguage.INSTANCE, filetext);
                PsiElement parent2 = containingTag.getParent();
                XmlTag tag = xmlFile.getDocument().getRootTag();
                XmlTag last = null;
                PsiElement[] children = tag.getChildren();
                for (int i = children.length - 1; i >= 0; i--) {
                    if (children[i] instanceof XmlTag element) {
                        XmlTag tag1 = (XmlTag) parent2.addAfter(element, containingTag);

                        if (last == null) {
                            last = tag1;
                        }
                    }
                }

                containingTag.delete();
                editor.getCaretModel().moveToOffset(last.getValue().getTextRange().getStartOffset());
            }
        }
    }

    private static String buildNewText(XmlTag xmlTag, String first, String second) {
        StringBuilder attrs = new StringBuilder();
        StringBuilder attrsWoId = new StringBuilder();
        for (XmlAttribute attribute : xmlTag.getAttributes()) {
            if (!"id".equals(attribute.getName())) {
                attrs.append(attribute.getName()).append("=\"").append(attribute.getValue()).append("\" ");
                attrsWoId.append(attribute.getName()).append("=\"").append(attribute.getValue()).append("\" ");
            }
            else {
                attrs.append(attribute.getName()).append("=\"").append(attribute.getValue()).append("\" ");
            }
        }

        StringBuilder sb = new StringBuilder();
        String name = xmlTag.getName();
        sb.append("<root><").append(name);
        if (attrs.length() > 0) {
            sb.append(' ').append(attrs);
        }
        sb.append('>');
        sb.append(first);
        sb.append("</").append(name).append("><").append(name);
        if (attrsWoId.length() > 0) {
            sb.append(' ').append(attrsWoId);
        }
        sb.append('>');
        sb.append(second).append("</").append(name).append("></root>");

        return sb.toString();
    }
}
