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
import consulo.language.codeStyle.CodeStyle;
import consulo.language.codeStyle.CodeStyleSettings;
import consulo.language.codeStyle.WrapType;
import consulo.language.codeStyle.property.CodeStyleChoice;
import consulo.language.codeStyle.property.CodeStyleChoices;
import consulo.language.codeStyle.property.CodeStylePageType;
import consulo.language.codeStyle.property.CodeStyleProperty;
import consulo.language.codeStyle.property.CodeStylePropertyGroup;
import consulo.language.codeStyle.property.CodeStyleValues;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.xml.codeStyle.localize.XmlCodeStyleLocalize;
import consulo.xml.language.XMLLanguage;

import java.util.List;

/**
 * The options of the code style only XML has. The names in {@code .editorconfig} are the ones of IntelliJ IDEA.
 *
 * @author VISTALL
 * @since 2026-12-27
 */
public final class XmlCodeStyle {
    /**
     * What stands between a tag and a CDATA section in it.
     */
    public enum CdataWhitespace {
        PRESERVE,
        NONE,
        NEW_LINES
    }

    static final int MAX_BLANK_LINES = 100;

    /**
     * Text is wrapped where it gets too long or not at all.
     */
    static final List<CodeStyleChoice<WrapType>> TEXT_WRAPS = CodeStyleChoices.WRAP.stream()
        .filter(choice -> choice.value() == WrapType.NONE || choice.value() == WrapType.NORMAL)
        .toList();

    private static final List<CodeStyleChoice<CdataWhitespace>> CDATA_WHITESPACES = List.of(
        new CodeStyleChoice<>(CdataWhitespace.PRESERVE, "preserve", XmlCodeStyleLocalize.cdataWhitespacePreserve(), List.of("0")),
        new CodeStyleChoice<>(CdataWhitespace.NONE, "none", XmlCodeStyleLocalize.cdataWhitespaceNone(), List.of("1")),
        new CodeStyleChoice<>(CdataWhitespace.NEW_LINES, "new_lines", XmlCodeStyleLocalize.cdataWhitespaceNewLines(), List.of("2"))
    );

    public static final CodeStylePropertyGroup GROUP = CodeStylePropertyGroup.create("XML");

    public static final CodeStylePageType OTHER = new CodeStylePageType("xml.other", XmlCodeStyleLocalize.pageOther());

    public static final CodeStyleProperty<Boolean> XML_KEEP_WHITESPACES = GROUP.bool("XML_KEEP_WHITESPACES")
        .title(XmlCodeStyleLocalize.optionKeepWhitespaces())
        .section(XmlCodeStyleLocalize.sectionSpaces())
        .externalName("keep_whitespaces")
        .build();

    public static final CodeStyleProperty<WrapType> XML_ATTRIBUTE_WRAP = GROUP.choice("XML_ATTRIBUTE_WRAP", CodeStyleChoices.WRAP)
        .title(XmlCodeStyleLocalize.optionAttributeWrap())
        .section(XmlCodeStyleLocalize.sectionWrapping())
        .defaultValue(WrapType.NORMAL)
        .externalName("attribute_wrap")
        .build();

    public static final CodeStyleProperty<WrapType> XML_TEXT_WRAP = GROUP.choice("XML_TEXT_WRAP", TEXT_WRAPS)
        .title(XmlCodeStyleLocalize.optionTextWrap())
        .section(XmlCodeStyleLocalize.sectionWrapping())
        .defaultValue(WrapType.NORMAL)
        .externalName("text_wrap")
        .build();

    public static final CodeStyleProperty<Boolean> XML_KEEP_LINE_BREAKS = GROUP.bool("XML_KEEP_LINE_BREAKS")
        .title(XmlCodeStyleLocalize.optionKeepLineBreaks())
        .section(XmlCodeStyleLocalize.sectionLineBreaks())
        .defaultValue(true)
        .externalName("keep_line_breaks")
        .build();

    public static final CodeStyleProperty<Boolean> XML_KEEP_LINE_BREAKS_IN_TEXT = GROUP.bool("XML_KEEP_LINE_BREAKS_IN_TEXT")
        .title(XmlCodeStyleLocalize.optionKeepLineBreaksInText())
        .section(XmlCodeStyleLocalize.sectionLineBreaks())
        .defaultValue(true)
        .externalName("keep_line_breaks_in_text")
        .build();

    public static final CodeStyleProperty<Integer> XML_KEEP_BLANK_LINES = GROUP.integer("XML_KEEP_BLANK_LINES", 0, MAX_BLANK_LINES)
        .title(XmlCodeStyleLocalize.optionKeepBlankLines())
        .section(XmlCodeStyleLocalize.sectionLineBreaks())
        .defaultValue(2)
        .externalName("keep_blank_lines")
        .build();

    public static final CodeStyleProperty<Boolean> XML_ALIGN_ATTRIBUTES = GROUP.bool("XML_ALIGN_ATTRIBUTES")
        .title(XmlCodeStyleLocalize.optionAlignAttributes())
        .section(XmlCodeStyleLocalize.sectionWrapping())
        .defaultValue(true)
        .externalName("align_attributes")
        .build();

    public static final CodeStyleProperty<Boolean> XML_ALIGN_TEXT = GROUP.bool("XML_ALIGN_TEXT")
        .title(XmlCodeStyleLocalize.optionAlignText())
        .section(XmlCodeStyleLocalize.sectionWrapping())
        .externalName("align_text")
        .build();

    public static final CodeStyleProperty<Boolean> XML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE =
        GROUP.bool("XML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE")
            .title(XmlCodeStyleLocalize.optionSpaceAroundEquality())
            .section(XmlCodeStyleLocalize.sectionSpaces())
            .externalName("space_around_equals_in_attribute")
            .build();

    public static final CodeStyleProperty<Boolean> XML_SPACE_AFTER_TAG_NAME = GROUP.bool("XML_SPACE_AFTER_TAG_NAME")
        .title(XmlCodeStyleLocalize.optionSpaceAfterTagName())
        .section(XmlCodeStyleLocalize.sectionSpaces())
        .externalName("space_after_tag_name")
        .build();

    public static final CodeStyleProperty<Boolean> XML_SPACE_INSIDE_EMPTY_TAG = GROUP.bool("XML_SPACE_INSIDE_EMPTY_TAG")
        .title(XmlCodeStyleLocalize.optionSpaceInsideEmptyTag())
        .section(XmlCodeStyleLocalize.sectionSpaces())
        .externalName("space_inside_empty_tag")
        .build();

    public static final CodeStyleProperty<CdataWhitespace> XML_WHITE_SPACE_AROUND_CDATA =
        GROUP.choice("XML_WHITE_SPACE_AROUND_CDATA", CDATA_WHITESPACES)
            .title(XmlCodeStyleLocalize.optionCdataWhitespaces())
            .section(XmlCodeStyleLocalize.sectionCdata())
            .externalName("keep_whitespaces_around_cdata")
            .build();

    public static final CodeStyleProperty<Boolean> XML_KEEP_WHITE_SPACES_INSIDE_CDATA = GROUP.bool("XML_KEEP_WHITE_SPACES_INSIDE_CDATA")
        .title(XmlCodeStyleLocalize.optionKeepCdataWhitespaces())
        .section(XmlCodeStyleLocalize.sectionCdata())
        .externalName("keep_whitespaces_inside_cdata")
        .build();

    private XmlCodeStyle() {
    }

    /**
     * @return the code style of XML for the file of the element
     */
    @RequiredReadAction
    public static CodeStyleValues of(PsiElement element) {
        PsiFile file = element.getContainingFile();
        return of(file == null ? CodeStyle.getSettings(element.getProject()) : CodeStyle.getSettings(file));
    }

    public static CodeStyleValues of(CodeStyleSettings settings) {
        return settings.getValues(XMLLanguage.INSTANCE);
    }
}
