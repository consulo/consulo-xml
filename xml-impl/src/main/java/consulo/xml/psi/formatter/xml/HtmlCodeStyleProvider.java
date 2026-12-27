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

import consulo.annotation.component.ExtensionImpl;
import consulo.html.language.HTMLLanguage;
import consulo.html.language.HtmlFileType;
import consulo.language.Language;
import consulo.language.codeStyle.property.CodeStyleDescription;
import consulo.language.codeStyle.property.CodeStylePage;
import consulo.language.codeStyle.property.LanguageCodeStyleProvider;
import consulo.language.codeStyle.property.StandardCodeStyle;
import consulo.language.codeStyle.property.StandardCodeStylePages;
import consulo.language.codeStyle.property.StandardIndents;
import consulo.xml.codeStyle.localize.XmlCodeStyleLocalize;

/**
 * @author VISTALL
 * @since 2026-12-27
 */
@ExtensionImpl
public class HtmlCodeStyleProvider implements LanguageCodeStyleProvider {
    /**
     * The sample shows how long lines are wrapped.
     */
    private static final int SAMPLE_RIGHT_MARGIN = 60;

    @Override
    public Language getLanguage() {
        return HTMLLanguage.INSTANCE;
    }

    @Override
    public void describe(CodeStyleDescription description) {
        description.group(HtmlCodeStyle.GROUP);
        description.indents(StandardIndents.SMART);

        description.page(XmlCodeStyle.OTHER)
            .add(
                StandardCodeStyle.RIGHT_MARGIN,
                StandardCodeStyle.VISUAL_GUIDES,
                StandardCodeStyle.WRAP_ON_TYPING,
                HtmlCodeStyle.HTML_KEEP_LINE_BREAKS,
                HtmlCodeStyle.HTML_KEEP_LINE_BREAKS_IN_TEXT,
                HtmlCodeStyle.HTML_KEEP_BLANK_LINES,
                HtmlCodeStyle.HTML_ATTRIBUTE_WRAP,
                HtmlCodeStyle.HTML_TEXT_WRAP,
                HtmlCodeStyle.HTML_ALIGN_ATTRIBUTES,
                HtmlCodeStyle.HTML_ALIGN_TEXT,
                HtmlCodeStyle.HTML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE,
                HtmlCodeStyle.HTML_SPACE_AFTER_TAG_NAME,
                HtmlCodeStyle.HTML_SPACE_INSIDE_EMPTY_TAG,
                HtmlCodeStyle.HTML_KEEP_WHITESPACES,
                HtmlCodeStyle.HTML_ELEMENTS_TO_INSERT_NEW_LINE_BEFORE,
                HtmlCodeStyle.HTML_ELEMENTS_TO_REMOVE_NEW_LINE_BEFORE,
                HtmlCodeStyle.HTML_DO_NOT_INDENT_CHILDREN_OF,
                HtmlCodeStyle.HTML_DO_NOT_ALIGN_CHILDREN_OF_MIN_LINES,
                HtmlCodeStyle.HTML_KEEP_WHITESPACES_INSIDE,
                HtmlCodeStyle.HTML_INLINE_ELEMENTS,
                HtmlCodeStyle.HTML_DONT_ADD_BREAKS_IF_INLINE_CONTENT
            );

        for (CodeStylePage page : description.getPages()) {
            page.sample(XmlCodeStyleLocalize.codestyleHtml(), HtmlFileType.INSTANCE).sampleRightMargin(SAMPLE_RIGHT_MARGIN);
        }

        description.page(StandardCodeStylePages.CODE_GENERATION)
            .add(StandardCodeStyle.LINE_COMMENT_AT_FIRST_COLUMN, StandardCodeStyle.BLOCK_COMMENT_AT_FIRST_COLUMN);
    }
}
