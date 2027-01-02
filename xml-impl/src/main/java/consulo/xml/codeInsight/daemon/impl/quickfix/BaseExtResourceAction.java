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
package consulo.xml.codeInsight.daemon.impl.quickfix;

import consulo.annotation.access.RequiredReadAction;
import consulo.codeEditor.Editor;
import consulo.language.editor.inspection.LocalQuickFix;
import consulo.language.editor.inspection.ProblemDescriptor;
import consulo.language.psi.PsiDocumentManager;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiMultiReference;
import consulo.language.psi.PsiReference;
import consulo.language.util.IncorrectOperationException;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.xml.language.psi.XmlFile;
import consulo.xml.psi.impl.source.resolve.reference.impl.providers.DependentNSReference;
import consulo.xml.psi.impl.source.resolve.reference.impl.providers.URLReference;
import org.jspecify.annotations.Nullable;

/**
 * @author mike
 */
abstract class BaseExtResourceAction implements LocalQuickFix {
    @Override
    @RequiredReadAction
    public boolean isAvailable(ProblemDescriptor descriptor) {
        PsiFile file = descriptor.getFile();
        if (!(file instanceof XmlFile)) {
            return false;
        }

        String uri = findUri(file, descriptor.getOffset());
        return uri != null && isAcceptableUri(uri);
    }

    protected boolean isAcceptableUri(String uri) {
        return true;
    }

    @Override
    @RequiredUIAccess
    public void applyFix(Project project, ProblemDescriptor descriptor) {
        PsiFile file = descriptor.getFile();
        int offset = descriptor.getOffset();

        PsiDocumentManager.getInstance(project).commitAllDocuments();

        String uri = findUri(file, offset);
        if (uri == null) {
            return;
        }

        doInvoke(file, offset, uri, descriptor.getEditor());
    }

    @Override
    public boolean startInWriteAction() {
        return false;
    }

    @RequiredUIAccess
    protected abstract void doInvoke(PsiFile file, int offset, String uri, Editor editor)
        throws IncorrectOperationException;

    @Nullable
    @RequiredReadAction
    public static String findUri(PsiFile file, int offset) {
        PsiReference currentRef = file.getViewProvider().findReferenceAt(offset, file.getLanguage());
        if (currentRef == null) {
            currentRef = file.getViewProvider().findReferenceAt(offset);
        }
        PsiReference[] references = currentRef instanceof PsiMultiReference multiReference
            ? multiReference.getReferences()
            : new PsiReference[]{currentRef};
        for (PsiReference reference : references) {
            if (reference instanceof URLReference || reference instanceof DependentNSReference) {
                return reference.getCanonicalText();
            }
        }
        return null;
    }
}