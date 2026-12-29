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
package consulo.xml.options.colors.pages;

import consulo.annotation.component.ExtensionImpl;
import consulo.application.Application;
import consulo.application.localize.ApplicationLocalize;
import consulo.colorScheme.EditorColorKey;
import consulo.colorScheme.TextAttributesKey;
import consulo.colorScheme.setting.AttributesDescriptor;
import consulo.colorScheme.setting.ColorDescriptor;
import consulo.configurable.localize.ConfigurableLocalize;
import consulo.language.editor.colorScheme.setting.ColorSettingsPage;
import consulo.language.editor.highlight.SyntaxHighlighter;
import consulo.localize.LocalizeValue;
import consulo.xml.codeInsight.daemon.impl.tagTreeHighlighting.XmlTagTreeHighlightingColors;
import consulo.xml.editor.XmlHighlighterColors;
import consulo.xml.ide.highlighter.HtmlFileHighlighter;
import jakarta.inject.Inject;

import java.util.Map;

@ExtensionImpl
public class HTMLColorsPage implements ColorSettingsPage {
  private static final AttributesDescriptor[] ATTRS = new AttributesDescriptor[]{
    new AttributesDescriptor(ConfigurableLocalize.optionsHtmlAttributeDescriptorCode(), XmlHighlighterColors.HTML_CODE),
    new AttributesDescriptor(ConfigurableLocalize.optionsHtmlAttributeDescriptorComment(), XmlHighlighterColors.HTML_COMMENT),
    new AttributesDescriptor(ConfigurableLocalize.optionsHtmlAttributeDescriptorTag(), XmlHighlighterColors.HTML_TAG),
    new AttributesDescriptor(ConfigurableLocalize.optionsHtmlAttributeDescriptorTagName(), XmlHighlighterColors.HTML_TAG_NAME),
    new AttributesDescriptor(ConfigurableLocalize.optionsHtmlAttributeDescriptorAttributeName(),
                             XmlHighlighterColors.HTML_ATTRIBUTE_NAME),
    new AttributesDescriptor(ConfigurableLocalize.optionsHtmlAttributeDescriptorAttributeValue(),
                             XmlHighlighterColors.HTML_ATTRIBUTE_VALUE),
    new AttributesDescriptor(ConfigurableLocalize.optionsHtmlAttributeDescriptorEntityReference(),
                             XmlHighlighterColors.HTML_ENTITY_REFERENCE),
  };

  private final Application myApplication;

  @Inject
  public HTMLColorsPage(Application application) {
    myApplication = application;
  }

  public LocalizeValue getDisplayName() {
    return ApplicationLocalize.titleHtml();
  }

  public AttributesDescriptor[] getAttributeDescriptors() {
    return ATTRS;
  }

  public ColorDescriptor[] getColorDescriptors() {
    // todo: make preview for it

    EditorColorKey[] colorKeys = XmlTagTreeHighlightingColors.getColorKeys();
    ColorDescriptor[] colorDescriptors = new ColorDescriptor[colorKeys.length];

    for (int i = 0; i < colorDescriptors.length; i++) {
      colorDescriptors[i] = new ColorDescriptor(ConfigurableLocalize.optionsHtmlAttributeDescriptorTagTree(i + 1),
                                                colorKeys[i], ColorDescriptor.Kind.BACKGROUND);
    }

    return colorDescriptors;
  }

  public SyntaxHighlighter getHighlighter() {
    return new HtmlFileHighlighter(myApplication);
  }

  public String getDemoText() {
    return "<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 3.2//EN\">\n" +
      "<!--\n" +
      "*        Sample comment\n" +
      "-->\n" +
      "<HTML>\n" +
      "<head>\n" +
      "<title>" + Application.get().getName() + "</title>\n" +
      "</head>\n" +
      "<body>\n" +
      "<h1>" + Application.get().getName() + "</h1>\n" +
      "<p><br><b><IMG border=0 height=12 src=\"images/hg.gif\" width=18 >\n" +
      "What is " + Application.get().getName() + "? &#x00B7; &Alpha; </b><br><br>\n" +
      "</body>\n" +
      "</html>";
  }

  public Map<String, TextAttributesKey> getAdditionalHighlightingTagToDescriptorMap() {
    return null;
  }
}