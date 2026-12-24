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
package consulo.xml.codeInspection.htmlInspections;

import consulo.annotation.access.RequiredWriteAction;
import consulo.codeEditor.Editor;
import consulo.language.editor.AutoPopupController;
import consulo.language.editor.inspection.LocalQuickFixAndIntentionActionOnPsiElement;
import consulo.language.editor.intention.preview.IntentionPreviewUtils;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.xml.localize.XmlErrorLocalize;
import consulo.xml.language.psi.XmlElementFactory;
import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlAttributeValue;
import org.jspecify.annotations.Nullable;

public class AddAttributeValueIntentionFix extends LocalQuickFixAndIntentionActionOnPsiElement {
    public AddAttributeValueIntentionFix(@Nullable PsiElement element) {
        super(element);
    }

    @Override
    public LocalizeValue getText() {
        return XmlErrorLocalize.addAttributeValueQuickfixText();
    }

    @Override
    @RequiredWriteAction
    public void invoke(
        Project project,
        PsiFile file,
        @Nullable Editor editor,
        PsiElement startElement,
        PsiElement endElement
    ) {
        XmlAttribute attribute = PsiTreeUtil.getNonStrictParentOfType(startElement, XmlAttribute.class);
        if (attribute == null || attribute.getValue() != null) {
            return;
        }

        XmlAttribute attributeWithValue = XmlElementFactory.getInstance(project).createXmlAttribute(attribute.getName(), "");
        PsiElement newAttribute = attribute.replace(attributeWithValue);

        if (editor != null && newAttribute instanceof XmlAttribute newAttribute1 && newAttribute1.isValid()) {
            XmlAttributeValue valueElement = newAttribute1.getValueElement();
            if (valueElement != null) {
                editor.getCaretModel().moveToOffset(valueElement.getTextOffset());
                if (!IntentionPreviewUtils.isIntentionPreviewActive()) {
                    AutoPopupController.getInstance(newAttribute1.getProject()).scheduleAutoPopup(editor);
                }
            }
        }
    }
}
