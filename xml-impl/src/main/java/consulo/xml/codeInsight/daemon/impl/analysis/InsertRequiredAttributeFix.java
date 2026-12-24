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
package consulo.xml.codeInsight.daemon.impl.analysis;

import consulo.xml.descriptor.XmlAttributeDescriptor;
import consulo.xml.descriptor.XmlElementDescriptor;
import com.intellij.xml.XmlExtension;
import com.intellij.xml.util.HtmlUtil;
import consulo.annotation.access.RequiredWriteAction;
import consulo.codeEditor.Editor;
import consulo.language.ast.ASTNode;
import consulo.language.editor.FileModificationService;
import consulo.language.editor.completion.lookup.LookupElement;
import consulo.language.editor.completion.lookup.LookupElementBuilder;
import consulo.language.editor.inspection.LocalQuickFixAndIntentionActionOnPsiElement;
import consulo.language.editor.intention.HighPriorityAction;
import consulo.language.editor.intention.preview.IntentionPreviewUtils;
import consulo.language.editor.template.*;
import consulo.language.impl.psi.SourceTreeToPsiMap;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.undoRedo.CommandProcessor;
import consulo.xml.localize.XmlErrorLocalize;
import consulo.html.language.psi.HtmlTag;
import consulo.xml.language.psi.XmlChildRole;
import consulo.xml.language.psi.XmlTag;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * @author anna
 * @since 2005-11-18
 */
public class InsertRequiredAttributeFix extends LocalQuickFixAndIntentionActionOnPsiElement implements HighPriorityAction {
    private final String myAttrName;
    private final String[] myValues;
    private static final String NAME_TEMPLATE_VARIABLE = "name";

    public InsertRequiredAttributeFix(XmlTag tag, String attrName, String... values) {
        super(tag);
        myAttrName = attrName;
        myValues = values;
    }

    @Override
    public LocalizeValue getText() {
        return XmlErrorLocalize.insertRequiredAttributeQuickfixText(myAttrName);
    }

    @Override
    public void invoke(
        Project project,
        PsiFile file,
        @Nullable Editor editor,
        PsiElement startElement,
        PsiElement endElement
    ) {
        if (!FileModificationService.getInstance().prepareFileForWrite(file)) {
            return;
        }
        XmlTag myTag = (XmlTag)startElement;
        ASTNode treeElement = SourceTreeToPsiMap.psiElementToTree(myTag);

        XmlElementDescriptor descriptor = myTag.getDescriptor();
        if (descriptor == null) {
            return;
        }
        XmlAttributeDescriptor attrDescriptor = descriptor.getAttributeDescriptor(myAttrName, myTag);
        boolean indirectSyntax = XmlExtension.getExtension(myTag.getContainingFile()).isIndirectSyntax(attrDescriptor);
        boolean insertShorthand = myTag instanceof HtmlTag && attrDescriptor != null && HtmlUtil.isBooleanAttribute(attrDescriptor, myTag);

        PsiElement anchor = SourceTreeToPsiMap.treeElementToPsi(XmlChildRole.EMPTY_TAG_END_FINDER.findChild(treeElement));

        boolean anchorIsEmptyTag = anchor != null;

        if (anchor == null) {
            anchor = SourceTreeToPsiMap.treeElementToPsi(XmlChildRole.START_TAG_END_FINDER.findChild(treeElement));
        }

        if (anchor == null) {
            return;
        }

        Template template = TemplateManager.getInstance(project).createTemplate("", "");
        if (indirectSyntax) {
            if (anchorIsEmptyTag) {
                template.addTextSegment(">");
            }
            template.addTextSegment("<jsp:attribute name=\"" + myAttrName + "\">");
        }
        else {
            template.addTextSegment(" " + myAttrName + (!insertShorthand ? "=\"" : ""));
        }

        Expression expression = new Expression() {
            TextResult result = new TextResult("");

            @Override
            public Result calculateResult(ExpressionContext context) {
                return result;
            }

            @Override
            public Result calculateQuickResult(ExpressionContext context) {
                return null;
            }

            @Override
            public LookupElement[] calculateLookupItems(ExpressionContext context) {
                LookupElement[] items = new LookupElement[myValues.length];

                for (int i = 0; i < items.length; i++) {
                    items[i] = LookupElementBuilder.create(myValues[i]);
                }
                return items;
            }
        };
        if (!insertShorthand) {
            template.addVariable(NAME_TEMPLATE_VARIABLE, expression, expression, true);
        }

        if (indirectSyntax) {
            template.addTextSegment("</jsp:attribute>");
            template.addEndVariable();
            if (anchorIsEmptyTag) {
                template.addTextSegment("</" + myTag.getName() + ">");
            }
        }
        else if (!insertShorthand) {
            template.addTextSegment("\"");
        }

        PsiElement anchor1 = anchor;

        Consumer<Editor> templateStarter = targetEditor -> {
            int textOffset = anchor1.getTextOffset();
            if (!anchorIsEmptyTag && indirectSyntax) {
                ++textOffset;
            }
            targetEditor.getCaretModel().moveToOffset(textOffset);
            if (anchorIsEmptyTag && indirectSyntax) {
                targetEditor.getDocument().deleteString(textOffset, textOffset + 2);
            }
            TemplateManager.getInstance(project).startTemplate(targetEditor, template);
        };

        Editor previewEditor = IntentionPreviewUtils.getPreviewEditor();
        if (previewEditor != null) {
            // a copy of the file is changed right here: no write action, no command
            templateStarter.accept(previewEditor);
            return;
        }

        Runnable runnable = new Runnable() {
            @Override
            @RequiredWriteAction
            public void run() {
                project.getApplication().runWriteAction(() -> templateStarter.accept(editor));
            }
        };

        if (!project.getApplication().isUnitTestMode()) {
            CommandProcessor.getInstance().newCommand()
                .project(project)
                .name(getText())
                .groupId(XmlErrorLocalize.insertRequiredAttributeQuickfixFamily())
                .inLater()
                .run(runnable);
        }
        else {
            runnable.run();
        }
    }

    @Override
    public boolean startInWriteAction() {
        return true;
    }
}
