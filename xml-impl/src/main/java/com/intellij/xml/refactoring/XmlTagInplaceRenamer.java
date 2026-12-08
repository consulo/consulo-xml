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
package com.intellij.xml.refactoring;

import consulo.codeEditor.Editor;
import consulo.codeEditor.EditorColors;
import consulo.codeEditor.markup.RangeHighlighter;
import consulo.document.util.TextRange;
import consulo.language.ast.ASTNode;
import consulo.language.editor.highlight.HighlightManager;
import consulo.language.editor.refactoring.localize.RefactoringLocalize;
import consulo.language.editor.refactoring.util.CommonRefactoringUtil;
import consulo.language.editor.template.*;
import consulo.language.editor.template.event.TemplateEditingAdapter;
import consulo.project.Project;
import consulo.undoRedo.CommandProcessor;
import consulo.util.collection.Stack;
import consulo.util.lang.Pair;
import consulo.xml.language.psi.XmlChildRole;
import consulo.xml.language.psi.XmlTag;

import java.util.ArrayList;
import java.util.List;

/**
 * @author spleaner
 * @since 2007-08-08
 */
public class XmlTagInplaceRenamer {
    private static final String PRIMARY_VARIABLE_NAME = "PrimaryVariable";
    private static final String OTHER_VARIABLE_NAME = "OtherVariable";

    private final Editor myEditor;

    private final static Stack<XmlTagInplaceRenamer> ourRenamersStack = new Stack<XmlTagInplaceRenamer>();
    private ArrayList<RangeHighlighter> myHighlighters;

    private XmlTagInplaceRenamer(Editor editor) {
        myEditor = editor;
    }

    public static void rename(Editor editor, XmlTag tag) {
        if (!ourRenamersStack.isEmpty()) {
            ourRenamersStack.peek().finish();
        }

        XmlTagInplaceRenamer renamer = new XmlTagInplaceRenamer(editor);
        ourRenamersStack.push(renamer);
        renamer.rename(tag);
    }

    private void rename(XmlTag tag) {
        Pair<ASTNode, ASTNode> pair = getNamePair(tag);
        if (pair == null) {
            return;
        }

        Project project = myEditor.getProject();
        if (project != null) {

            List<TextRange> highlightRanges = new ArrayList<TextRange>();
            highlightRanges.add(pair.first.getTextRange());
            if (pair.second != null) {
                highlightRanges.add(pair.second.getTextRange());
            }

            if (!CommonRefactoringUtil.checkReadOnlyStatus(project, tag)) {
                return;
            }

            myHighlighters = new ArrayList<RangeHighlighter>();

            CommandProcessor.getInstance().newCommand()
                .project(project)
                .name(RefactoringLocalize.renameTitle())
                .inWriteAction()
                .run(() -> {
                    int offset = myEditor.getCaretModel().getOffset();
                    myEditor.getCaretModel().moveToOffset(tag.getTextOffset());

                    Template t = buildTemplate(tag, pair);
                    TemplateManager.getInstance(project).startTemplate(
                        myEditor,
                        t,
                        new TemplateEditingAdapter() {
                            @Override
                            public void templateFinished(Template template, boolean brokenOff) {
                                finish();
                            }

                            @Override
                            public void templateCancelled(Template template) {
                                finish();
                            }
                        },
                        (variableName, value) -> value.length() == 0 || value.charAt(value.length() - 1) != ' '
                    );

                    // restore old offset
                    myEditor.getCaretModel().moveToOffset(offset);

                    addHighlights(highlightRanges, myEditor, myHighlighters);
                });
        }
    }

    private void finish() {
        ourRenamersStack.pop();

        if (myHighlighters != null) {
            HighlightManager highlightManager = HighlightManager.getInstance(myEditor.getProject());
            for (RangeHighlighter highlighter : myHighlighters) {
                highlightManager.removeSegmentHighlighter(myEditor, highlighter);
            }
        }
    }

    private Pair<ASTNode, ASTNode> getNamePair(XmlTag tag) {
        int offset = myEditor.getCaretModel().getOffset();

        ASTNode node = tag.getNode();
        assert node != null;

        ASTNode startTagName = XmlChildRole.START_TAG_NAME_FINDER.findChild(node);
        if (startTagName == null) {
            return null;
        }

        ASTNode endTagName = XmlChildRole.CLOSING_TAG_NAME_FINDER.findChild(node);

        ASTNode selected = (endTagName == null ||
            startTagName.getTextRange().contains(offset) ||
            startTagName.getTextRange().contains(offset - 1))
            ? startTagName
            : endTagName;
        ASTNode other = (selected == startTagName) ? endTagName : startTagName;

        return new Pair<ASTNode, ASTNode>(selected, other);
    }

    private static Template buildTemplate(XmlTag tag, Pair<ASTNode, ASTNode> pair) {
        TemplateBuilder builder = TemplateBuilderFactory.getInstance().createTemplateBuilder(tag);

        final ASTNode selected = pair.first;
        ASTNode other = pair.second;

        builder.replaceElement(selected.getPsi(), PRIMARY_VARIABLE_NAME, new EmptyExpression() {
            public Result calculateQuickResult(ExpressionContext context) {
                return new TextResult(selected.getText());
            }

            public Result calculateResult(ExpressionContext context) {
                return new TextResult(selected.getText());
            }
        }, true);

        if (other != null) {
            builder.replaceElement(other.getPsi(), OTHER_VARIABLE_NAME, PRIMARY_VARIABLE_NAME, false);
        }

        return builder.buildInlineTemplate();
    }

    private static void addHighlights(List<TextRange> ranges, Editor editor, ArrayList<RangeHighlighter> highlighters) {
        HighlightManager highlightManager = HighlightManager.getInstance(editor.getProject());
        for (TextRange range : ranges) {
            highlightManager.addOccurrenceHighlight(
                editor,
                range.getStartOffset(),
                range.getEndOffset(),
                EditorColors.WRITE_SEARCH_RESULT_ATTRIBUTES,
                0,
                highlighters
            );
        }

        for (RangeHighlighter highlighter : highlighters) {
            highlighter.setGreedyToLeft(true);
            highlighter.setGreedyToRight(true);
        }
    }
}
