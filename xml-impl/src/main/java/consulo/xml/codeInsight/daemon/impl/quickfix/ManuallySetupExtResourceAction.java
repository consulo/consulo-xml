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

import consulo.annotation.component.ExtensionImpl;
import consulo.codeEditor.Editor;
import consulo.language.editor.intention.IntentionMetaData;
import consulo.language.psi.PsiFile;
import consulo.language.util.IncorrectOperationException;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.ui.UIAccess;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.xml.javaee.ExternalResourceManager;
import consulo.xml.javaee.MapExternalResourceDialog;
import consulo.xml.localize.XmlLocalize;

/**
 * @author mike
 */
@ExtensionImpl
@IntentionMetaData(ignoreId = "xml.manually.setup.external.resource", fileExtensions = "xml", categories = "XML")
public class ManuallySetupExtResourceAction extends BaseExtResourceAction {
    @Override
    public LocalizeValue getText() {
        return XmlLocalize.manuallySetupExternalResource();
    }

    @Override
    @RequiredUIAccess
    protected void doInvoke(PsiFile file, int offset, String uri, Editor editor)
        throws IncorrectOperationException {
        Project project = file.getProject();
        MapExternalResourceDialog.showAsync(null, project, file, uri, null).whenCompleteAsync((mapping, error) -> {
            if (error == null) {
                project.getApplication().runWriteAction(
                    () -> ExternalResourceManager.getInstance().addResource(mapping.uri(), mapping.location())
                );
            }
        }, UIAccess.current());
    }

    @Override
    public boolean startInWriteAction() {
        return false;
    }
}
