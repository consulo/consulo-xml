package consulo.xml.codeInsight.daemon.impl.analysis;

import consulo.language.editor.FileModificationService;
import consulo.language.editor.inspection.LocalQuickFix;
import consulo.language.editor.inspection.ProblemDescriptor;
import consulo.language.psi.PsiErrorElement;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.xml.localize.XmlErrorLocalize;

class UnescapeAction implements LocalQuickFix {
    private static final String AMP_ENTITY = "&amp;";

    private final PsiErrorElement myElement;

    public UnescapeAction(PsiErrorElement element) {
        myElement = element;
    }

    @Override
    public LocalizeValue getName() {
        return XmlErrorLocalize.escapeAmpersandQuickfix();
    }

    @Override
    public void applyFix(Project project, ProblemDescriptor descriptor) {
        if (!FileModificationService.getInstance().prepareFileForWrite(descriptor.getFile())) {
            return;
        }
        int textOffset = myElement.getTextOffset();
        descriptor.getEditor().getDocument().replaceString(textOffset, textOffset + 1, AMP_ENTITY);
    }

    @Override
    public boolean startInWriteAction() {
        return true;
    }
}
