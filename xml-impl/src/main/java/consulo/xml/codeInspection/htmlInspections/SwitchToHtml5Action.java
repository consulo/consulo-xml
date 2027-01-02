/*
 * Copyright 2000-2010 JetBrains s.r.o.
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

import com.intellij.xml.Html5SchemaProvider;
import consulo.language.editor.DaemonCodeAnalyzer;
import consulo.language.editor.inspection.LocalQuickFix;
import consulo.language.editor.inspection.ProblemDescriptor;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.xml.javaee.ExternalResourceManagerEx;
import consulo.xml.localize.XmlErrorLocalize;
import org.jspecify.annotations.Nullable;

/**
 * @author Eugene.Kudelevsky
 */
public class SwitchToHtml5Action implements LocalQuickFix {
    @Override
    public LocalizeValue getName() {
        return XmlErrorLocalize.switchToHtml5QuickfixText();
    }

    @Override
    public boolean startInWriteAction() {
        return true;
    }

    @Override
    public void applyFix(Project project, ProblemDescriptor descriptor) {
        ExternalResourceManagerEx.getInstanceEx().setDefaultHtmlDoctype(Html5SchemaProvider.getHtml5SchemaLocation(), project);
        DaemonCodeAnalyzer.getInstance(project).restart();
    }

    @Nullable
    @Override
    public PsiElement getElementToMakeWritable(PsiFile currentFile) {
        // the project settings are changed, not the file
        return null;
    }
}
