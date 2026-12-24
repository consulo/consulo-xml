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

import consulo.annotation.access.RequiredReadAction;
import consulo.language.editor.inspection.LocalQuickFix;
import consulo.language.editor.inspection.ProblemDescriptor;
import consulo.language.editor.inspection.scheme.InspectionProfile;
import consulo.language.editor.inspection.scheme.InspectionProjectProfileManager;
import consulo.language.editor.inspection.scheme.InspectionToolWrapper;
import consulo.language.editor.intention.preview.IntentionPreviewInfo;
import consulo.language.psi.PsiElement;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.virtualFileSystem.fileType.UnknownFileType;

public class AddCustomHtmlElementIntentionAction implements LocalQuickFix {
    private final String myName;
    private final LocalizeValue myText;
    private String myInspectionKey;

    public AddCustomHtmlElementIntentionAction(String inspectionKey, String name, LocalizeValue text) {
        myInspectionKey = inspectionKey;
        myName = name;
        myText = text;
    }

    @Override
    public LocalizeValue getName() {
        return myText;
    }

    @Override
    @RequiredUIAccess
    public void applyFix(Project project, ProblemDescriptor descriptor) {
        PsiElement element = descriptor.getPsiElement();

        InspectionProfile profile = InspectionProjectProfileManager.getInstance(project).getInspectionProfile();
        profile.<HtmlUnknownElementInspection, BaseXmlEntitiesInspectionState>modifyToolSettings(
            myInspectionKey,
            element,
            (tool, state) -> state.addEntry(myName)
        );
    }

    @Override
    public boolean startInWriteAction() {
        return false;
    }

    @Override
    @RequiredReadAction
    public IntentionPreviewInfo generatePreview(Project project, ProblemDescriptor previewDescriptor) {
        return generateXmlEntitiesInspectionDiffPreview(project, myInspectionKey, myName);
    }

    /**
     * @return the change of the list of additional entries of the inspection, the settings are not touched
     */
    static IntentionPreviewInfo generateXmlEntitiesInspectionDiffPreview(Project project, String inspectionShortName, String name) {
        InspectionProfile profile = InspectionProjectProfileManager.getInstance(project).getInspectionProfile();
        InspectionToolWrapper tool = profile.getInspectionTool(inspectionShortName, project);
        if (tool != null && tool.getState() instanceof BaseXmlEntitiesInspectionState<?> state) {
            String list = String.join(",", state.getEntities());
            return new IntentionPreviewInfo.CustomDiff(UnknownFileType.INSTANCE, list, list.isBlank() ? name : list + "," + name);
        }
        return IntentionPreviewInfo.EMPTY;
    }
}
