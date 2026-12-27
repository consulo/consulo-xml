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
import consulo.language.Language;
import consulo.language.codeStyle.property.CodeStyleDescription;
import consulo.language.codeStyle.property.CodeStylePage;
import consulo.language.codeStyle.property.LanguageCodeStyleProvider;
import consulo.language.codeStyle.property.StandardCodeStyle;
import consulo.language.codeStyle.property.StandardCodeStylePages;
import consulo.language.codeStyle.property.StandardIndents;
import consulo.xml.codeStyle.localize.XmlCodeStyleLocalize;
import consulo.xml.language.XMLLanguage;
import consulo.xml.language.XmlFileType;

/**
 * @author VISTALL
 * @since 2026-12-27
 */
@ExtensionImpl
public class XmlCodeStyleProvider implements LanguageCodeStyleProvider {
    /**
     * The sample shows how long lines are wrapped.
     */
    private static final int SAMPLE_RIGHT_MARGIN = 60;

    @Override
    public Language getLanguage() {
        return XMLLanguage.INSTANCE;
    }

    @Override
    public void describe(CodeStyleDescription description) {
        description.group(XmlCodeStyle.GROUP);
        description.indents(StandardIndents.SMART);

        description.page(XmlCodeStyle.OTHER)
            .add(
                StandardCodeStyle.RIGHT_MARGIN,
                StandardCodeStyle.VISUAL_GUIDES,
                StandardCodeStyle.WRAP_ON_TYPING,
                XmlCodeStyle.XML_KEEP_LINE_BREAKS,
                XmlCodeStyle.XML_KEEP_LINE_BREAKS_IN_TEXT,
                XmlCodeStyle.XML_KEEP_BLANK_LINES,
                XmlCodeStyle.XML_ATTRIBUTE_WRAP,
                XmlCodeStyle.XML_TEXT_WRAP,
                XmlCodeStyle.XML_ALIGN_ATTRIBUTES,
                XmlCodeStyle.XML_ALIGN_TEXT,
                XmlCodeStyle.XML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE,
                XmlCodeStyle.XML_SPACE_AFTER_TAG_NAME,
                XmlCodeStyle.XML_SPACE_INSIDE_EMPTY_TAG,
                XmlCodeStyle.XML_KEEP_WHITESPACES,
                XmlCodeStyle.XML_WHITE_SPACE_AROUND_CDATA,
                XmlCodeStyle.XML_KEEP_WHITE_SPACES_INSIDE_CDATA
            );

        for (CodeStylePage page : description.getPages()) {
            page.sample(XmlCodeStyleLocalize.codestyleXml(), XmlFileType.INSTANCE).sampleRightMargin(SAMPLE_RIGHT_MARGIN);
        }

        description.page(StandardCodeStylePages.CODE_GENERATION)
            .add(StandardCodeStyle.LINE_COMMENT_AT_FIRST_COLUMN, StandardCodeStyle.BLOCK_COMMENT_AT_FIRST_COLUMN);
    }
}
