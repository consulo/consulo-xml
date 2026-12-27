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
package consulo.xml.it.codeStyle;

import consulo.html.language.HTMLLanguage;
import consulo.it.AllowLogError;
import consulo.it.CodeInsightTestFixture;
import consulo.it.HeadlessProjectExtension;
import consulo.language.codeStyle.CodeStyleSettings;
import consulo.language.codeStyle.WrapType;
import consulo.language.codeStyle.internal.state.CodeStyleSchemeState;
import consulo.language.codeStyle.internal.state.CodeStyleXml;
import consulo.language.codeStyle.property.CodeStyleDescription;
import consulo.language.codeStyle.property.CodeStyleProperty;
import consulo.language.codeStyle.property.CodeStyleValues;
import consulo.language.codeStyle.property.StandardCodeStyle;
import consulo.util.jdom.JDOMUtil;
import consulo.xml.language.XMLLanguage;
import consulo.xml.psi.formatter.xml.HtmlCodeStyle;
import consulo.xml.psi.formatter.xml.XmlCodeStyle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.StringReader;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The code style of XML and HTML, from the saved state to the formatted text.
 *
 * @author VISTALL
 * @since 2026-12-27
 */
@ExtendWith(HeadlessProjectExtension.class)
public class XmlCodeStyleTest {
    /**
     * As the versions before the properties have written it: HTML had no group, its options were among the general ones.
     */
    private static final String OLD_XML = """
        <value version="173">
          <option name="RIGHT_MARGIN" value="100" />
          <option name="OF_A_NEWER_VERSION" value="x" />
          <option name="HTML_ATTRIBUTE_WRAP" value="5" />
          <option name="HTML_KEEP_BLANK_LINES" value="0" />
          <option name="HTML_SPACE_AROUND_EQUALITY_IN_ATTRINUTE" value="true" />
          <option name="HTML_ELEMENTS_TO_INSERT_NEW_LINE_BEFORE" value="" />
          <option name="HTML_INLINE_ELEMENTS" value="a, b,i" />
          <XML>
            <option name="XML_TEXT_WRAP" value="0" />
            <option name="XML_WHITE_SPACE_AROUND_CDATA" value="2" />
          </XML>
          <codeStyleSettings language="HTML">
            <indentOptions>
              <option name="INDENT_SIZE" value="2" />
            </indentOptions>
          </codeStyleSettings>
        </value>
        """;

    private static CodeStyleSettings load(String xml) throws Exception {
        CodeStyleSettings settings = new CodeStyleSettings();
        settings.loadState(CodeStyleXml.readScheme(JDOMUtil.load(new StringReader(xml))));
        return settings;
    }

    @Test
    public void oldSettingsAreRead() throws Exception {
        CodeStyleSettings settings = load(OLD_XML);

        CodeStyleValues html = HtmlCodeStyle.of(settings);
        assertThat(html.get(HtmlCodeStyle.HTML_ATTRIBUTE_WRAP)).isEqualTo(WrapType.CHOP_DOWN_IF_LONG);
        assertThat(html.get(HtmlCodeStyle.HTML_KEEP_BLANK_LINES)).isZero();
        assertThat(html.get(HtmlCodeStyle.HTML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE)).as("had a typo in the name").isTrue();
        assertThat(html.get(HtmlCodeStyle.HTML_ELEMENTS_TO_INSERT_NEW_LINE_BEFORE)).as("made empty").isEmpty();
        assertThat(html.get(HtmlCodeStyle.HTML_INLINE_ELEMENTS)).containsExactly("a", "b", "i");
        assertThat(html.get(HtmlCodeStyle.HTML_ALIGN_ATTRIBUTES)).as("the default").isTrue();
        assertThat(html.get(StandardCodeStyle.INDENT_SIZE)).isEqualTo(2);

        CodeStyleValues xml = XmlCodeStyle.of(settings);
        assertThat(xml.get(XmlCodeStyle.XML_TEXT_WRAP)).isEqualTo(WrapType.NONE);
        assertThat(xml.get(XmlCodeStyle.XML_WHITE_SPACE_AROUND_CDATA)).isEqualTo(XmlCodeStyle.CdataWhitespace.NEW_LINES);
        assertThat(xml.get(StandardCodeStyle.INDENT_SIZE)).isEqualTo(4);
    }

    @Test
    public void optionsOfHtmlMoveToItsGroup() throws Exception {
        CodeStyleSettings settings = load(OLD_XML);
        CodeStyleSchemeState state = settings.getState();
        assertThat(state.general).containsOnlyKeys("RIGHT_MARGIN", "OF_A_NEWER_VERSION");
        assertThat(state.getGroup("HTMLCodeStyleSettings"))
            .containsEntry("HTML_ATTRIBUTE_WRAP", "on_every_item")
            .containsEntry("HTML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE", "true")
            .containsEntry("HTML_ELEMENTS_TO_INSERT_NEW_LINE_BEFORE", "")
            .containsEntry("HTML_INLINE_ELEMENTS", "a,b,i")
            .hasSize(5);
        assertThat(state.getGroup("XML"))
            .containsEntry("XML_TEXT_WRAP", "off")
            .containsEntry("XML_WHITE_SPACE_AROUND_CDATA", "new_lines");
        assertThat(state.xml).as("nothing is left as xml").isNull();

        CodeStyleSettings again = new CodeStyleSettings();
        again.loadState(state);
        assertThat(again.getState()).isEqualTo(state);
        assertThat(again).isEqualTo(settings);
        assertThat(load(OLD_XML).clone().getState()).as("a copy nobody has read before").isEqualTo(state);
    }

    @Test
    public void nothingIsWrittenForDefaults() {
        CodeStyleSchemeState state = new CodeStyleSettings().getState();
        assertThat(state.getGroup("HTMLCodeStyleSettings")).isNull();
        assertThat(state.getGroup("XML")).isNull();
        assertThat(state.getLanguage("HTML")).isNull();
    }

    /**
     * A project shared with IntelliJ IDEA has these in its {@code .editorconfig}.
     */
    @Test
    public void namesOfIntellijIdea() {
        CodeStyleDescription xml = CodeStyleDescription.forLanguage(XMLLanguage.INSTANCE);
        assertThat(xml.getExternalId()).isEqualTo("xml");
        assertExternalName(xml, "attribute_wrap", XmlCodeStyle.XML_ATTRIBUTE_WRAP);
        assertExternalName(xml, "space_around_equals_in_attribute", XmlCodeStyle.XML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE);
        assertExternalName(xml, "keep_whitespaces_around_cdata", XmlCodeStyle.XML_WHITE_SPACE_AROUND_CDATA);
        assertExternalName(xml, "keep_whitespaces_inside_cdata", XmlCodeStyle.XML_KEEP_WHITE_SPACES_INSIDE_CDATA);

        CodeStyleDescription html = CodeStyleDescription.forLanguage(HTMLLanguage.INSTANCE);
        assertThat(html.getExternalId()).isEqualTo("html");
        assertExternalName(html, "keep_blank_lines", HtmlCodeStyle.HTML_KEEP_BLANK_LINES);
        assertExternalName(html, "space_around_equality_in_attribute", HtmlCodeStyle.HTML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE);
        assertExternalName(html, "add_new_line_before_tags", HtmlCodeStyle.HTML_ELEMENTS_TO_INSERT_NEW_LINE_BEFORE);
        assertExternalName(html, "do_not_break_if_inline_tags", HtmlCodeStyle.HTML_DONT_ADD_BREAKS_IF_INLINE_CONTENT);
    }

    private static void assertExternalName(CodeStyleDescription description, String name, CodeStyleProperty<?> property) {
        assertThat(description.findByExternalName(name)).as(name).isSameAs(property);
    }

    @Test
    public void optionsOfXmlReachTheFormatter(CodeInsightTestFixture fixture) throws Exception {
        String text = "<desert><dune id=\"a\"   height=\"1\"/><note><![CDATA[x < y]]></note></desert>";
        CodeStyleSettings settings = new CodeStyleSettings();
        assertThat(XmlFormatting.format(fixture, "xml", text, settings)).isEqualTo("""
            <desert>
                <dune id="a" height="1"/>
                <note><![CDATA[x < y]]></note>
            </desert>""");

        CodeStyleValues values = XmlCodeStyle.of(settings);
        values.set(StandardCodeStyle.INDENT_SIZE, 2);
        values.set(XmlCodeStyle.XML_ATTRIBUTE_WRAP, WrapType.ALWAYS);
        values.set(XmlCodeStyle.XML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE, true);
        values.set(XmlCodeStyle.XML_SPACE_INSIDE_EMPTY_TAG, true);
        assertThat(XmlFormatting.format(fixture, "xml", text, settings)).isEqualTo("""
            <desert>
              <dune id = "a"
                    height = "1" />
              <note><![CDATA[x < y]]></note>
            </desert>""");
    }

    /**
     * XHTML is not a dialect of HTML, but is formatted as it.
     */
    @Test
    // the injectors need a module which is not there in a test
    @AllowLogError("consulo.language.inject.advanced.Configuration")
    public void optionsOfHtmlReachTheFormatter(CodeInsightTestFixture fixture) throws Exception {
        String text = "<html><body><p>a <b>b</b></p><div><i>c</i><span>d</span></div></body></html>";
        CodeStyleSettings settings = new CodeStyleSettings();
        CodeStyleValues values = HtmlCodeStyle.of(settings);
        values.set(HtmlCodeStyle.HTML_DO_NOT_INDENT_CHILDREN_OF, List.of("html"));
        values.set(HtmlCodeStyle.HTML_INLINE_ELEMENTS, List.of("b", "span"));
        String expected = """
            <html>
            <body><p>a <b>b</b></p>

                <div>
                    <i>c</i>
                    <span>d</span></div>
            </body>
            </html>""";
        for (String extension : List.of("html", "xhtml")) {
            assertThat(XmlFormatting.format(fixture, extension, text, settings)).as(extension).isEqualTo(expected);
        }
    }
}
