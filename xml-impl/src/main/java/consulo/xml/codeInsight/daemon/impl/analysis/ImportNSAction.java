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
package consulo.xml.codeInsight.daemon.impl.analysis;

import com.intellij.xml.XmlNamespaceHelper;
import consulo.codeEditor.Editor;
import consulo.document.RangeMarker;
import consulo.language.editor.WriteCommandAction;
import consulo.language.editor.hint.QuestionAction;
import consulo.language.psi.PsiDocumentManager;
import consulo.language.psi.PsiElement;
import consulo.project.Project;
import consulo.ui.ex.popup.JBPopupFactory;
import consulo.xml.language.psi.XmlFile;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * @author Dmitry Avdeev
 */
public class ImportNSAction implements QuestionAction {
    private final Set<String> myNamespaces;
    private final XmlFile myFile;
    private final PsiElement myElement;
    private final Editor myEditor;
    private final String myTitle;

    public ImportNSAction(Set<String> namespaces, XmlFile file, PsiElement element, Editor editor, String title) {
        myNamespaces = namespaces;
        myFile = file;
        myElement = element;
        myEditor = editor;
        myTitle = title;
    }

    @Override
    public boolean execute() {
        List<String> namespaces = myNamespaces.stream().sorted().toList();
        int offset = myElement.getTextOffset();
        RangeMarker marker = myEditor.getDocument().createRangeMarker(offset, offset);
        Consumer<String> onChosen = namespace -> {
            Project project = myFile.getProject();
            new WriteCommandAction.Simple(project, myFile) {
                protected void run() throws Throwable {
                    XmlNamespaceHelper extension = XmlNamespaceHelper.getHelper(myFile);
                    String prefix = extension.getNamespacePrefix(myElement);
                    extension.insertNamespaceDeclaration(
                        myFile,
                        myEditor,
                        Collections.singleton(namespace),
                        prefix,
                        s -> {
                            PsiDocumentManager.getInstance(myFile.getProject())
                                .doPostponedOperationsAndUnblockDocument(myEditor.getDocument());
                            PsiElement element = myFile.findElementAt(marker.getStartOffset());
                            if (element != null) {
                                extension.qualifyWithPrefix(s, element, myEditor.getDocument());
                            }
                        }
                    );
                }
            }.execute();
        };
        if (namespaces.size() == 1) {
            onChosen.accept(namespaces.getFirst());
        }
        else {
            myEditor.showPopupInBestPositionFor(
                JBPopupFactory.getInstance().createListPopup(new NamespaceListPopupStep(myTitle, namespaces, onChosen))
            );
        }

        return true;
    }
}
