/*
 * Copyright 2013-2026 consulo.io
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
package consulo.xml.psi.formatter.xml;

import consulo.annotation.access.RequiredReadAction;
import consulo.html.language.HTMLLanguage;
import consulo.language.codeStyle.CodeStyle;
import consulo.language.codeStyle.CodeStyleSettings;
import consulo.language.codeStyle.WrapType;
import consulo.language.codeStyle.property.CodeStyleChoices;
import consulo.language.codeStyle.property.CodeStyleProperty;
import consulo.language.codeStyle.property.CodeStylePropertyGroup;
import consulo.language.codeStyle.property.CodeStyleValues;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.xml.codeStyle.localize.XmlCodeStyleLocalize;

import java.util.List;

/**
 * The options of the code style only HTML has, XHTML and the templates of HTML use them too. The names in {@code .editorconfig} are
 * the ones of IntelliJ IDEA.
 *
 * @author VISTALL
 * @since 2026-12-27
 */
public final class HtmlCodeStyle {
    private static final int MAX_LINES = 100000;

    public static final CodeStylePropertyGroup GROUP = CodeStylePropertyGroup.create("HTMLCodeStyleSettings");

    public static final CodeStyleProperty<Boolean> HTML_KEEP_WHITESPACES = GROUP.bool("HTML_KEEP_WHITESPACES")
        .title(XmlCodeStyleLocalize.optionKeepWhitespaces())
        .section(XmlCodeStyleLocalize.sectionSpaces())
        .externalName("keep_whitespaces")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<WrapType> HTML_ATTRIBUTE_WRAP = GROUP.choice("HTML_ATTRIBUTE_WRAP", CodeStyleChoices.WRAP)
        .title(XmlCodeStyleLocalize.optionAttributeWrap())
        .section(XmlCodeStyleLocalize.sectionWrapping())
        .defaultValue(WrapType.NORMAL)
        .externalName("attribute_wrap")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<WrapType> HTML_TEXT_WRAP = GROUP.choice("HTML_TEXT_WRAP", XmlCodeStyle.TEXT_WRAPS)
        .title(XmlCodeStyleLocalize.optionTextWrap())
        .section(XmlCodeStyleLocalize.sectionWrapping())
        .defaultValue(WrapType.NORMAL)
        .externalName("text_wrap")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<Boolean> HTML_KEEP_LINE_BREAKS = GROUP.bool("HTML_KEEP_LINE_BREAKS")
        .title(XmlCodeStyleLocalize.optionKeepLineBreaks())
        .section(XmlCodeStyleLocalize.sectionLineBreaks())
        .defaultValue(true)
        .externalName("keep_line_breaks")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<Boolean> HTML_KEEP_LINE_BREAKS_IN_TEXT = GROUP.bool("HTML_KEEP_LINE_BREAKS_IN_TEXT")
        .title(XmlCodeStyleLocalize.optionKeepLineBreaksInText())
        .section(XmlCodeStyleLocalize.sectionLineBreaks())
        .defaultValue(true)
        .externalName("keep_line_breaks_in_text")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<Integer> HTML_KEEP_BLANK_LINES =
        GROUP.integer("HTML_KEEP_BLANK_LINES", 0, XmlCodeStyle.MAX_BLANK_LINES)
            .title(XmlCodeStyleLocalize.optionKeepBlankLines())
            .section(XmlCodeStyleLocalize.sectionLineBreaks())
            .defaultValue(2)
            .externalName("keep_blank_lines")
            .oldGeneral()
            .build();

    public static final CodeStyleProperty<Boolean> HTML_ALIGN_ATTRIBUTES = GROUP.bool("HTML_ALIGN_ATTRIBUTES")
        .title(XmlCodeStyleLocalize.optionAlignAttributes())
        .section(XmlCodeStyleLocalize.sectionWrapping())
        .defaultValue(true)
        .externalName("align_attributes")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<Boolean> HTML_ALIGN_TEXT = GROUP.bool("HTML_ALIGN_TEXT")
        .title(XmlCodeStyleLocalize.optionAlignText())
        .section(XmlCodeStyleLocalize.sectionWrapping())
        .externalName("align_text")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<Boolean> HTML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE =
        GROUP.bool("HTML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE")
            .title(XmlCodeStyleLocalize.optionSpaceAroundEquality())
            .section(XmlCodeStyleLocalize.sectionSpaces())
            .externalName("space_around_equality_in_attribute")
            .oldName("HTML_SPACE_AROUND_EQUALITY_IN_ATTRINUTE")
            .oldGeneral()
            .build();

    public static final CodeStyleProperty<Boolean> HTML_SPACE_AFTER_TAG_NAME = GROUP.bool("HTML_SPACE_AFTER_TAG_NAME")
        .title(XmlCodeStyleLocalize.optionSpaceAfterTagName())
        .section(XmlCodeStyleLocalize.sectionSpaces())
        .externalName("space_after_tag_name")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<Boolean> HTML_SPACE_INSIDE_EMPTY_TAG = GROUP.bool("HTML_SPACE_INSIDE_EMPTY_TAG")
        .title(XmlCodeStyleLocalize.optionSpaceInsideEmptyTag())
        .section(XmlCodeStyleLocalize.sectionSpaces())
        .externalName("space_inside_empty_tag")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<List<String>> HTML_ELEMENTS_TO_INSERT_NEW_LINE_BEFORE =
        GROUP.list("HTML_ELEMENTS_TO_INSERT_NEW_LINE_BEFORE")
            .title(XmlCodeStyleLocalize.optionInsertNewLineBefore())
            .section(XmlCodeStyleLocalize.sectionTags())
            .defaultValue(List.of("body", "div", "p", "form", "h1", "h2", "h3"))
            .externalName("add_new_line_before_tags")
            .oldGeneral()
            .build();

    public static final CodeStyleProperty<List<String>> HTML_ELEMENTS_TO_REMOVE_NEW_LINE_BEFORE =
        GROUP.list("HTML_ELEMENTS_TO_REMOVE_NEW_LINE_BEFORE")
            .title(XmlCodeStyleLocalize.optionRemoveNewLineBefore())
            .section(XmlCodeStyleLocalize.sectionTags())
            .defaultValue(List.of("br"))
            .externalName("remove_new_line_before_tags")
            .oldGeneral()
            .build();

    public static final CodeStyleProperty<List<String>> HTML_DO_NOT_INDENT_CHILDREN_OF = GROUP.list("HTML_DO_NOT_INDENT_CHILDREN_OF")
        .title(XmlCodeStyleLocalize.optionDoNotIndentChildrenOf())
        .section(XmlCodeStyleLocalize.sectionTags())
        .defaultValue(List.of("html", "body", "thead", "tbody", "tfoot"))
        .externalName("do_not_indent_children_of_tags")
        .oldGeneral()
        .build();

    /**
     * 0 if they are always indented.
     */
    public static final CodeStyleProperty<Integer> HTML_DO_NOT_ALIGN_CHILDREN_OF_MIN_LINES =
        GROUP.integer("HTML_DO_NOT_ALIGN_CHILDREN_OF_MIN_LINES", 0, MAX_LINES)
            .title(XmlCodeStyleLocalize.optionDoNotIndentChildrenOfMinLines())
            .section(XmlCodeStyleLocalize.sectionTags())
            .externalName("do_not_align_children_of_min_lines")
            .oldGeneral()
            .build();

    public static final CodeStyleProperty<List<String>> HTML_KEEP_WHITESPACES_INSIDE = GROUP.list("HTML_KEEP_WHITESPACES_INSIDE")
        .title(XmlCodeStyleLocalize.optionKeepWhitespacesInside())
        .section(XmlCodeStyleLocalize.sectionTags())
        .defaultValue(List.of("span", "pre", "textarea"))
        .externalName("keep_whitespaces_inside")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<List<String>> HTML_INLINE_ELEMENTS = GROUP.list("HTML_INLINE_ELEMENTS")
        .title(XmlCodeStyleLocalize.optionInlineElements())
        .section(XmlCodeStyleLocalize.sectionTags())
        .defaultValue(List.of(
            "a", "abbr", "acronym", "b", "basefont", "bdo", "big", "br", "cite", "code", "dfn", "em", "font",
            "i", "img", "input", "kbd", "label", "q", "s", "samp", "select", "span", "strike", "strong", "sub", "sup",
            "textarea", "tt", "u", "var"
        ))
        .externalName("inline_tags")
        .oldGeneral()
        .build();

    public static final CodeStyleProperty<List<String>> HTML_DONT_ADD_BREAKS_IF_INLINE_CONTENT =
        GROUP.list("HTML_DONT_ADD_BREAKS_IF_INLINE_CONTENT")
            .title(XmlCodeStyleLocalize.optionDoNotBreakIfInlineContent())
            .section(XmlCodeStyleLocalize.sectionTags())
            .defaultValue(List.of("title", "h1", "h2", "h3", "h4", "h5", "h6", "p"))
            .externalName("do_not_break_if_inline_tags")
            .oldGeneral()
            .build();

    private HtmlCodeStyle() {
    }

    /**
     * @return the code style of HTML for the file of the element
     */
    @RequiredReadAction
    public static CodeStyleValues of(PsiElement element) {
        PsiFile file = element.getContainingFile();
        return of(file == null ? CodeStyle.getSettings(element.getProject()) : CodeStyle.getSettings(file));
    }

    public static CodeStyleValues of(CodeStyleSettings settings) {
        return settings.getValues(HTMLLanguage.INSTANCE);
    }
}
