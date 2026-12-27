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

import consulo.document.util.TextRange;
import consulo.language.codeStyle.CodeStyleSettings;
import consulo.language.codeStyle.property.CodeStyleValues;
import consulo.language.codeStyle.FormattingDocumentModel;
import consulo.language.codeStyle.WrapType;
import consulo.language.ast.ASTNode;
import consulo.language.impl.psi.SourceTreeToPsiMap;
import consulo.language.psi.PsiElement;
import consulo.language.ast.TokenType;
import consulo.language.impl.ast.LeafElement;
import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlElementType;
import consulo.xml.language.psi.XmlTag;

import java.util.List;

public class HtmlPolicy extends XmlFormattingPolicy {

  protected final CodeStyleSettings mySettings;
  protected final CodeStyleValues myHtmlSettings;

  public HtmlPolicy(CodeStyleSettings settings, FormattingDocumentModel documentModel) {
    super(documentModel);
    mySettings = settings;
    myHtmlSettings = HtmlCodeStyle.of(settings);
  }

  public boolean indentChildrenOf(XmlTag parentTag) {
    if (parentTag == null) {
      return true;
    }
    PsiElement firstChild = findFirstNonEmptyChild(parentTag);

    if (firstChild == null) {
      return false;
    }

    if (firstChild.getNode().getElementType() != XmlElementType.XML_START_TAG_START) {
      return false;
    }

    if (myHtmlSettings.get(HtmlCodeStyle.HTML_DO_NOT_ALIGN_CHILDREN_OF_MIN_LINES) > 0 &&
        getLines(parentTag) > myHtmlSettings.get(HtmlCodeStyle.HTML_DO_NOT_ALIGN_CHILDREN_OF_MIN_LINES)) {
      return false;
    }
    else {
      return !checkName(parentTag, myHtmlSettings.get(HtmlCodeStyle.HTML_DO_NOT_INDENT_CHILDREN_OF));
    }
  }

  private PsiElement findFirstNonEmptyChild(XmlTag parentTag) {
    PsiElement result = parentTag.getFirstChild();
    while (result != null && result.getTextLength() == 0) {
      result = result.getNextSibling();
    }
    return result;
  }

  private int getLines(XmlTag parentTag) {
    TextRange textRange = parentTag.getTextRange();
    return myDocumentModel.getLineNumber(textRange.getEndOffset()) - myDocumentModel.getLineNumber(textRange.getStartOffset());
  }

  public boolean insertLineBreakBeforeTag(XmlTag xmlTag) {
    PsiElement prev = xmlTag.getPrevSibling();
    if (prev == null) return false;
    ASTNode prevNode = SourceTreeToPsiMap.psiElementToTree(prev);
    while (prevNode != null && containsWhiteSpacesOnly(prevNode)) {
      prevNode = prevNode.getTreePrev();
    }
    if (prevNode == null) return false;
    if (!(SourceTreeToPsiMap.treeElementToPsi(prevNode) instanceof XmlTag)) return false;
    return checkName(xmlTag, myHtmlSettings.get(HtmlCodeStyle.HTML_ELEMENTS_TO_INSERT_NEW_LINE_BEFORE));
  }

  @Override
  public boolean insertLineBreakBeforeFirstAttribute(XmlAttribute attribute) {
    return false;
  }

  @Override
  public boolean insertLineBreakAfterTagBegin(XmlTag tag) {
    return false;
  }

  private boolean containsWhiteSpacesOnly(ASTNode node) {
    if (node == null) return false;
    if (node.getElementType() == TokenType.WHITE_SPACE) return true;
    if (node instanceof LeafElement) return false;
    ASTNode child = node.getFirstChildNode();
    while (child != null) {
      if (!containsWhiteSpacesOnly(child)) return false;
      child = child.getTreeNext();
    }
    return true;
  }

  public boolean removeLineBreakBeforeTag(XmlTag xmlTag) {
    return checkName(xmlTag, myHtmlSettings.get(HtmlCodeStyle.HTML_ELEMENTS_TO_REMOVE_NEW_LINE_BEFORE));
  }

  protected boolean checkName(XmlTag tag, List<String> names) {
    for (String name : names) {
      if (name.equalsIgnoreCase(tag.getName())) return true;
    }
    return false;
  }

  public boolean keepWhiteSpacesInsideTag(XmlTag tag) {
    return checkName(tag, myHtmlSettings.get(HtmlCodeStyle.HTML_KEEP_WHITESPACES_INSIDE)) || "jsp:attribute".equals(tag.getName());
  }

  public WrapType getWrappingTypeForTagEnd(XmlTag xmlTag) {
    return shouldBeWrapped(xmlTag) ? WrapType.ALWAYS : WrapType.NORMAL;
  }

  public WrapType getWrappingTypeForTagBegin(XmlTag tag) {
    if (shouldBeWrapped(tag)) {
      return WrapType.ALWAYS;
    }

    if (!isInlineTag(tag)) {

      if (checkName(tag, myHtmlSettings.get(HtmlCodeStyle.HTML_DONT_ADD_BREAKS_IF_INLINE_CONTENT))) {
        if (hasInlineContentOnly(tag)) return WrapType.NORMAL;
      }

      return WrapType.ALWAYS;
    }

    return WrapType.NORMAL;
  }

  private boolean hasInlineContentOnly(XmlTag tag) {
    XmlTag[] tags = tag.getSubTags();
    for (int i = 0; i < tags.length; i++) {
      XmlTag xmlTag = tags[i];
      if (!isInlineTag(xmlTag)) return false;
      if (!hasInlineContentOnly(xmlTag)) return false;
    }

    return true;
  }

  protected boolean isInlineTag(XmlTag tag) {
    return checkName(tag, myHtmlSettings.get(HtmlCodeStyle.HTML_INLINE_ELEMENTS));
  }

  protected boolean shouldBeWrapped(XmlTag tag) {
    return false;
  }

  public boolean isTextElement(XmlTag tag) {
    return isInlineTag(tag);
  }

  public int getTextWrap(XmlTag tag) {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_TEXT_WRAP).getLegacyRepresentation();
  }

  public int getAttributesWrap() {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_ATTRIBUTE_WRAP).getLegacyRepresentation();
  }

  public boolean getShouldAlignAttributes() {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_ALIGN_ATTRIBUTES);
  }

  public boolean getShouldAlignText() {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_ALIGN_TEXT);
  }

  public boolean getShouldKeepWhiteSpaces() {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_KEEP_WHITESPACES);
  }

  public boolean getShouldAddSpaceAroundEqualityInAttribute() {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_SPACE_AROUND_EQUALITY_IN_ATTRIBUTE);
  }

  public boolean getShouldAddSpaceAroundTagName() {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_SPACE_AFTER_TAG_NAME);
  }

  public int getKeepBlankLines() {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_KEEP_BLANK_LINES);
  }

  public boolean getShouldKeepLineBreaks() {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_KEEP_LINE_BREAKS);
  }

  public boolean getShouldKeepLineBreaksInText() {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_KEEP_LINE_BREAKS_IN_TEXT);
  }

  @Override
  public boolean getKeepWhiteSpacesInsideCDATA() {
    return true;
  }

  @Override
  public XmlCodeStyle.CdataWhitespace getWhiteSpaceAroundCDATAOption() {
    return XmlCodeStyle.CdataWhitespace.PRESERVE;
  }

  public CodeStyleSettings getSettings() {
    return mySettings;
  }

  public boolean addSpaceIntoEmptyTag() {
    return myHtmlSettings.get(HtmlCodeStyle.HTML_SPACE_INSIDE_EMPTY_TAG);
  }

  public boolean shouldSaveSpacesBetweenTagAndText() {
    return true;
  }
}
