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
package consulo.xml.psi.impl.source.resolve.reference.impl.providers;

import com.intellij.xml.impl.schema.XmlNSDescriptorImpl;
import com.intellij.xml.util.XmlUtil;
import consulo.fileEditor.FileEditorManager;
import consulo.language.editor.FileModificationService;
import consulo.language.editor.inspection.LocalQuickFix;
import consulo.language.editor.inspection.ProblemDescriptor;
import consulo.language.editor.template.Template;
import consulo.language.editor.template.TemplateManager;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.localize.LocalizeValue;
import consulo.navigation.OpenFileDescriptor;
import consulo.navigation.OpenFileDescriptorFactory;
import consulo.project.Project;
import consulo.ui.UIAccess;
import consulo.xml.language.psi.XmlFile;
import consulo.xml.language.psi.XmlTag;

import java.util.function.Function;

class CreateXmlElementIntentionAction implements LocalQuickFix {
    private final Function<String, LocalizeValue> myTextPattern;
    protected final TypeOrElementOrAttributeReference myRef;
    private boolean myIsAvailableEvaluated;
    private XmlFile myTargetFile;
    private final String myDeclarationTagName;

    CreateXmlElementIntentionAction(
        Function<String, LocalizeValue> textPattern,
        String declarationTagName,
        TypeOrElementOrAttributeReference ref
    ) {
        myTextPattern = textPattern;
        myRef = ref;
        myDeclarationTagName = declarationTagName;
    }

    @Override
    public LocalizeValue getName() {
        return myTextPattern.apply(XmlUtil.findLocalNameByQualifiedName(myRef.getCanonicalText()));
    }

    @Override
    public boolean isAvailable(ProblemDescriptor descriptor) {
        if (!myIsAvailableEvaluated) {
            XmlTag tag = PsiTreeUtil.getParentOfType(myRef.getElement(), XmlTag.class);
            if (tag != null) {
                XmlNSDescriptorImpl nsDescriptor = myRef.getDescriptor(tag, myRef.getCanonicalText());

                if (nsDescriptor != null
                    && nsDescriptor.getDescriptorFile() != null
                    && nsDescriptor.getDescriptorFile().isWritable()) {
                    myTargetFile = nsDescriptor.getDescriptorFile();
                }
            }
            myIsAvailableEvaluated = true;
        }
        return myTargetFile != null;
    }

    @Override
    public void applyFix(Project project, ProblemDescriptor descriptor) {
        if (!FileModificationService.getInstance().prepareFileForWrite(descriptor.getFile())) {
            return;
        }

        XmlTag rootTag = myTargetFile.getDocument().getRootTag();

        OpenFileDescriptor fileDescriptor = OpenFileDescriptorFactory.getInstance(project)
            .builder(myTargetFile.getVirtualFile())
            .offset(rootTag.getValue().getTextRange().getEndOffset())
            .build();

        TemplateManager manager = TemplateManager.getInstance(project);
        Template template = manager.createTemplate("", "");

        addTextTo(template, rootTag);

        UIAccess uiAccess = UIAccess.current();
        // the editor is not available at once, the template is started when the file is opened
        FileEditorManager.getInstance(project).openTextEditorAsync(fileDescriptor, true).whenCompleteAsync((targetEditor, error) -> {
            if (error != null || targetEditor == null || targetEditor.isDisposed() || project.isDisposed()) {
                return;
            }
            manager.startTemplate(targetEditor, template);
        }, uiAccess);
    }

    protected void addTextTo(Template template, XmlTag rootTag) {
        String schemaPrefix = rootTag.getPrefixByNamespace(XmlUtil.XML_SCHEMA_URI);
        if (!schemaPrefix.isEmpty()) {
            schemaPrefix += ":";
        }

        template.addTextSegment(
            "<" + schemaPrefix + myDeclarationTagName + " name=\"" + XmlUtil.findLocalNameByQualifiedName(myRef.getCanonicalText()) + "\">"
        );
        template.addEndVariable();
        template.addTextSegment(
            "</" + schemaPrefix + myDeclarationTagName + ">\n"
        );
        template.setToReformat(true);
    }

    @Override
    public boolean startInWriteAction() {
        return true;
    }
}
