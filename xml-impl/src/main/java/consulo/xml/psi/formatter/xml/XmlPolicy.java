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
package consulo.xml.psi.formatter.xml;

import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiWhiteSpace;
import consulo.language.codeStyle.CodeStyleSettings;
import consulo.language.codeStyle.property.CodeStyleValues;
import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlTag;
import consulo.xml.language.psi.XmlText;
import consulo.language.codeStyle.FormattingDocumentModel;
import consulo.language.codeStyle.WrapType;
import consulo.language.psi.PsiErrorElement;

public class XmlPolicy extends XmlFormattingPolicy{
  private final CodeStyleSettings mySettings;
  private final CodeStyleValues myXmlSettings;

  public XmlPolicy(CodeStyleSettings settings, FormattingDocumentModel documentModel) {
    super(documentModel);
    mySettings = settings;
    myXmlSettings = XmlCodeStyle.of(settings);
  }

  public boolean indentChildrenOf(XmlTag parentTag) {
    return !(parentTag.getFirstChild() instanceof PsiErrorElement);
  }

  public boolean insertLineBreakBeforeTag(XmlTag xmlTag) {
    return false;
  }

  @Override
  public boolean insertLineBreakBeforeFirstAttribute(XmlAttribute attribute) {
    return false;
  }

  @Override
  public boolean insertLineBreakAfterTagBegin(XmlTag tag) {
    return false;
  }

  public boolean removeLineBreakBeforeTag(XmlTag xmlTag) {
    return false;
  }

  public WrapType getWrappingTypeForTagEnd(XmlTag xmlTag) {
    return xmlTag.getSubTags().length > 0 ? WrapType.ALWAYS
           : WrapType.NORMAL;
  }

  public WrapType getWrappingTypeForTagBegin(XmlTag tag) {
    PsiElement element = tag.getNextSibling();
    if (element instanceof XmlText && !(element.getFirstChild() instanceof PsiWhiteSpace) && tag.getSubTags().length == 0) return WrapType.NORMAL;
    return WrapType.ALWAYS;
  }

  public boolean isTextElement(XmlTag tag) {
    return false;
  }

  public boolean keepWhiteSpacesInsideTag(XmlTag tag) {
    return false;
  }

  public int getTextWrap(XmlTag tag) {
    return myXmlSettings.get(XmlCodeStyle.XML_TEXT_WRAP).getLegacyRepresentation();
  }

  public int getAttributesWrap() {
    return myXmlSettings.get(XmlCodeStyle.XML_ATTRIBUTE_WRAP).getLegacyRepresentation();
  }

  public boolean getShouldAlignAttributes() {
    return myXmlSettings.get(XmlCodeStyle.XML_ALIGN_ATTRIBUTES);
  }
  public boolean getShouldAlignText() {
    return myXmlSettings.get(XmlCodeStyle.XML_ALIGN_TEXT);
  }

  public boolean getShouldKeepWhiteSpaces() {
    return myXmlSettings.get(XmlCodeStyle.XML_KEEP_WHITESPACES);
  }

  public boolean getShouldAddSpaceAroundEqualityInAttribute() {
    return myXmlSettings.get(XmlCodeStyle.XML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE);
  }

  public boolean getShouldAddSpaceAroundTagName() {
    return myXmlSettings.get(XmlCodeStyle.XML_SPACE_AFTER_TAG_NAME);
  }

  public int getKeepBlankLines() {
    return myXmlSettings.get(XmlCodeStyle.XML_KEEP_BLANK_LINES);
  }

  public boolean getShouldKeepLineBreaks() {
    return myXmlSettings.get(XmlCodeStyle.XML_KEEP_LINE_BREAKS);
  }

  public boolean getShouldKeepLineBreaksInText() {
    return myXmlSettings.get(XmlCodeStyle.XML_KEEP_LINE_BREAKS_IN_TEXT);
  }

  @Override
  public boolean getKeepWhiteSpacesInsideCDATA() {
    return myXmlSettings.get(XmlCodeStyle.XML_KEEP_WHITE_SPACES_INSIDE_CDATA);
  }

  @Override
  public XmlCodeStyle.CdataWhitespace getWhiteSpaceAroundCDATAOption() {
    return myXmlSettings.get(XmlCodeStyle.XML_WHITE_SPACE_AROUND_CDATA);
  }

  public CodeStyleSettings getSettings() {
    return mySettings;
  }

  public boolean addSpaceIntoEmptyTag() {
    return myXmlSettings.get(XmlCodeStyle.XML_SPACE_INSIDE_EMPTY_TAG);
  }

  public boolean shouldSaveSpacesBetweenTagAndText() {
    return false;
  }

}
