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
package consulo.xml.codeInspection.htmlInspections;

import consulo.annotation.access.RequiredWriteAction;
import consulo.document.Document;
import consulo.language.ast.ASTNode;
import consulo.language.editor.FileModificationService;
import consulo.language.editor.inspection.LocalQuickFix;
import consulo.language.editor.inspection.ProblemDescriptor;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiErrorElement;
import consulo.language.util.IncorrectOperationException;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.xml.language.psi.XmlChildRole;
import consulo.xml.language.psi.XmlTag;
import consulo.xml.language.psi.XmlToken;
import consulo.xml.localize.XmlErrorLocalize;

/**
 * @author spleaner
 */
public class RemoveExtraClosingTagIntentionAction implements LocalQuickFix {
    @Override
    public LocalizeValue getName() {
        return XmlErrorLocalize.removeExtraClosingTagQuickfix();
    }

    @Override
    public boolean startInWriteAction() {
        return true;
    }

    @RequiredWriteAction
    private static void doFix(PsiElement element) throws consulo.language.util.IncorrectOperationException {
        PsiElement tagElement = element instanceof PsiErrorElement ? element : element.getParent();
        if (!(tagElement instanceof XmlTag) && !(tagElement instanceof PsiErrorElement)) {
            return;
        }

        if (tagElement instanceof PsiErrorElement) {
            tagElement.delete();
        }
        else {
            ASTNode astNode = tagElement.getNode();
            if (astNode != null) {
                ASTNode endTagStart = XmlChildRole.CLOSING_TAG_START_FINDER.findChild(astNode);
                if (endTagStart != null) {
                    Document document = tagElement.getContainingFile().getViewProvider().getDocument();
                    if (document != null) {
                        document.deleteString(endTagStart.getStartOffset(), tagElement.getLastChild().getTextRange().getEndOffset());
                    }
                }
            }
        }
    }

    @Override
    @RequiredWriteAction
    public void applyFix(Project project, ProblemDescriptor descriptor) {
        PsiElement element = descriptor.getPsiElement();
        // the highlighting has the error element, the inspection the token in it
        if (element == null || !element.isValid() || !(element instanceof XmlToken || element instanceof PsiErrorElement)) {
            return;
        }
        if (!FileModificationService.getInstance().prepareFileForWrite(element.getContainingFile())) {
            return;
        }
        doFix(element);
    }
}
