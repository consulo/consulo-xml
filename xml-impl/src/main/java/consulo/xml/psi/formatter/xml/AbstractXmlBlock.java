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
import consulo.language.Language;
import consulo.language.ast.ASTNode;
import consulo.language.ast.IElementType;
import consulo.language.ast.TokenSet;
import consulo.language.ast.TokenType;
import consulo.language.codeStyle.*;
import consulo.language.file.FileViewProvider;
import consulo.language.impl.ast.LeafElement;
import consulo.language.impl.ast.TreeElement;
import consulo.language.impl.ast.TreeUtil;
import consulo.language.impl.psi.SourceTreeToPsiMap;
import consulo.language.parser.ParserDefinition;
import consulo.language.psi.PsiComment;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.resolve.PsiElementProcessor;
import consulo.language.template.TemplateLanguageFileViewProvider;
import consulo.logging.Logger;
import consulo.util.collection.ContainerUtil;
import consulo.html.language.HTMLLanguage;
import consulo.xhtml.language.XHTMLLanguage;
import consulo.xml.language.XMLLanguage;
import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlChildRole;
import consulo.xml.language.psi.XmlElement;
import consulo.xml.language.psi.XmlElementType;
import consulo.xml.language.psi.XmlTag;
import consulo.xml.language.psi.XmlToken;
import consulo.xml.language.psi.XmlTokenType;

import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;


public abstract class AbstractXmlBlock extends AbstractBlock {
  protected XmlFormattingPolicy myXmlFormattingPolicy;
  protected XmlInjectedLanguageBlockBuilder myInjectedBlockBuilder;
  private boolean myPreserveSpace;

  protected AbstractXmlBlock(ASTNode node,
                             Wrap wrap,
                             Alignment alignment,
                             XmlFormattingPolicy policy) {
    this(node, wrap, alignment, policy, false);
  }


  protected AbstractXmlBlock(ASTNode node,
                             Wrap wrap,
                             Alignment alignment,
                             XmlFormattingPolicy policy,
                             boolean preserveSpace) {
    super(node, wrap, alignment);
    myXmlFormattingPolicy = policy;
    if (node.getTreeParent() == null) {
      myXmlFormattingPolicy.setRootBlock(node, this);
    }
    myInjectedBlockBuilder = new XmlInjectedLanguageBlockBuilder(myXmlFormattingPolicy);
    myPreserveSpace = shouldPreserveSpace(node, preserveSpace);
  }


  /**
   * Handles xml:space='preserve|default' attribute.
   * See <a href="http://www.w3.org/TR/2004/REC-xml-20040204/#sec-white-space">Extensible Markup Language (XML) 1.0 (Third Edition),
   * White Space Handling</a>
   *
   * @return True if the space must be preserved (xml:space='preserve'), false if the attribute
   *         contains 'default'. If the attribute is not defined, return the current value.
   */ 
  private static boolean shouldPreserveSpace(ASTNode node, boolean defaultValue) {
    if (node.getPsi() instanceof XmlTag) {
      XmlTag tag = (XmlTag)node.getPsi();
      if (tag != null) {
        XmlAttribute spaceAttr = tag.getAttribute("xml:space");
        if (spaceAttr != null) {
          String value = spaceAttr.getValue();
          if ("preserve".equals(value)) {
            return true;
          }
          if ("default".equals(value))  {
            return false;
          }
        }
      }
    }
    return defaultValue;
  }
  
  public boolean isPreserveSpace() {
    return myPreserveSpace;
  }


  public static WrapType getWrapType(int type) {
    if (type == CommonCodeStyleSettings.DO_NOT_WRAP) return WrapType.NONE;
    if (type == CommonCodeStyleSettings.WRAP_ALWAYS) return WrapType.ALWAYS;
    if (type == CommonCodeStyleSettings.WRAP_AS_NEEDED) return WrapType.NORMAL;
    return WrapType.CHOP_DOWN_IF_LONG;
  }

  protected Alignment chooseAlignment(ASTNode child, Alignment attrAlignment, Alignment textAlignment) {
    if (myNode.getElementType() == XmlElementType.XML_TEXT) return getAlignment();
    IElementType elementType = child.getElementType();
    if (elementType == XmlElementType.XML_ATTRIBUTE && myXmlFormattingPolicy.getShouldAlignAttributes()) return attrAlignment;
    if (elementType == XmlElementType.XML_TEXT && myXmlFormattingPolicy.getShouldAlignText()) return textAlignment;
    return null;
  }

  private Wrap getTagEndWrapping(XmlTag parent) {
    return Wrap.createWrap(myXmlFormattingPolicy.getWrappingTypeForTagEnd(parent), true);
  }

  protected Wrap chooseWrap(ASTNode child, Wrap tagBeginWrap, Wrap attrWrap, Wrap textWrap) {
    if (myNode.getElementType() == XmlElementType.XML_TEXT) return textWrap;
    IElementType elementType = child.getElementType();
    if (elementType == XmlElementType.XML_ATTRIBUTE) return attrWrap;
    if (elementType == XmlTokenType.XML_START_TAG_START) return tagBeginWrap;
    if (elementType == XmlTokenType.XML_END_TAG_START) {
      PsiElement parent = SourceTreeToPsiMap.treeElementToPsi(child.getTreeParent());
      if (parent instanceof XmlTag) {
        XmlTag tag = (XmlTag)parent;
        if (canWrapTagEnd(tag)) {
          return getTagEndWrapping(tag);
        }
      }
      return null;
    }
    if (elementType == XmlElementType.XML_TEXT || elementType == XmlTokenType.XML_DATA_CHARACTERS) return textWrap;
    return null;
  }

  protected boolean canWrapTagEnd(XmlTag tag) {
    return tag.getSubTags().length > 0;
  }

  protected XmlTag getTag() {
    return getTag(myNode);
  }

  protected static XmlTag getTag(ASTNode node) {
    PsiElement element = SourceTreeToPsiMap.treeElementToPsi(node);
    if (element instanceof XmlTag) {
      return (XmlTag)element;
    }
    else {
      return null;
    }
  }

  protected Wrap createTagBeginWrapping(XmlTag tag) {
    return Wrap.createWrap(myXmlFormattingPolicy.getWrappingTypeForTagBegin(tag), true);
  }

  protected
  @Nullable
  ASTNode processChild(List<Block> result,
                       ASTNode child,
                       Wrap wrap,
                       Alignment alignment,
                       Indent indent) {
    Language myLanguage = myNode.getPsi().getLanguage();
    PsiElement childPsi = child.getPsi();
    Language childLanguage = childPsi.getLanguage();
    if (useMyFormatter(myLanguage, childLanguage, childPsi)) {

      XmlTag tag = getAnotherTreeTag(child);
      if (tag != null
          && containsTag(tag)
          && doesNotIntersectSubTagsWith(tag)) {
        ASTNode currentChild = createAnotherTreeNode(result, child, tag, indent, wrap, alignment);

        if (currentChild == null) {
          return null;
        }

        while (currentChild != null && currentChild.getTreeParent() != myNode && currentChild.getTreeParent() != child.getTreeParent()) {
          currentChild = processAllChildrenFrom(result, currentChild, wrap, alignment, indent);
          if (currentChild != null && (currentChild.getTreeParent() == myNode || currentChild.getTreeParent() == child.getTreeParent())) {
            return currentChild;
          }
          if (currentChild != null) {
            currentChild = currentChild.getTreeParent();

          }
        }

        return currentChild;
      }

      processSimpleChild(child, indent, result, wrap, alignment);
      return child;
    }
    else {
      myInjectedBlockBuilder.addInjectedLanguageBlockWrapper(result, child, indent, 0, null);
      return child;
    }
  }

  protected boolean doesNotIntersectSubTagsWith(PsiElement tag) {
    TextRange tagRange = tag.getTextRange();
    XmlTag[] subTags = getSubTags();
    for (XmlTag subTag : subTags) {
      TextRange subTagRange = subTag.getTextRange();
      if (subTagRange.getEndOffset() < tagRange.getStartOffset()) continue;
      if (subTagRange.getStartOffset() > tagRange.getEndOffset()) return true;

      if (tagRange.getStartOffset() > subTagRange.getStartOffset() && tagRange.getEndOffset() < subTagRange.getEndOffset()) return false;
      if (tagRange.getEndOffset() > subTagRange.getStartOffset() && tagRange.getEndOffset() < subTagRange.getEndOffset()) return false;

    }
    return true;
  }

  private XmlTag[] getSubTags() {

    if (myNode instanceof XmlTag) {
      return ((XmlTag)myNode.getPsi()).getSubTags();
    }
    else if (myNode.getPsi() instanceof XmlElement) {
      return collectSubTags((XmlElement)myNode.getPsi());
    }
    else {
      return new XmlTag[0];
    }

  }

  private static XmlTag[] collectSubTags(XmlElement node) {
    final List<XmlTag> result = new ArrayList<XmlTag>();
    node.processElements(new PsiElementProcessor() {
      public boolean execute(PsiElement element) {
        if (element instanceof XmlTag) {
          result.add((XmlTag)element);
        }
        return true;
      }
    }, node);
    return result.toArray(new XmlTag[result.size()]);
  }

  protected boolean containsTag(PsiElement tag) {
    ASTNode closingTagStart = XmlChildRole.CLOSING_TAG_START_FINDER.findChild(myNode);
    ASTNode startTagStart = XmlChildRole.START_TAG_END_FINDER.findChild(myNode);

    if (closingTagStart == null && startTagStart == null) {
      return tag.getTextRange().getEndOffset() <= myNode.getTextRange().getEndOffset();
    }
    else if (closingTagStart == null) {
      return false;
    }
    else {
      return tag.getTextRange().getEndOffset() <= closingTagStart.getTextRange().getEndOffset();
    }
  }

  private ASTNode processAllChildrenFrom(List<Block> result,
                                         ASTNode child,
                                         Wrap wrap,
                                         Alignment alignment,
                                         Indent indent) {
    ASTNode resultNode = child;
    ASTNode currentChild = child.getTreeNext();
    while (currentChild != null && currentChild.getElementType() != XmlTokenType.XML_END_TAG_START) {
      if (!containsWhiteSpacesOnly(currentChild)) {
        currentChild = processChild(result, currentChild, wrap, alignment, indent);
        resultNode = currentChild;
      }
      if (currentChild != null) {
        currentChild = currentChild.getTreeNext();
      }
    }
    return resultNode;
  }

  protected void processSimpleChild(final ASTNode child,
                                  final Indent indent,
                                  List<Block> result,
                                  final Wrap wrap,
                                  final Alignment alignment) {
    if (isXmlTag(child)) {
      result.add(createTagBlock(child, indent != null ? indent : Indent.getNoneIndent(), wrap, alignment));
    } else if (child.getElementType() == XmlElementType.XML_DOCTYPE) {
      result.add(
        new XmlBlock(child, wrap, alignment, myXmlFormattingPolicy, indent, null, isPreserveSpace()) {
          protected Wrap getDefaultWrap(ASTNode node) {
            IElementType type = node.getElementType();
            return type == XmlTokenType.XML_ATTRIBUTE_VALUE_TOKEN
                   ? Wrap.createWrap(getWrapType(myXmlFormattingPolicy.getAttributesWrap()), false) : null;
          }
        }
      );
    }
    else {
      result.add(createSimpleChild(child, indent, wrap, alignment, null));
    }
  }


  protected XmlBlock createSimpleChild(ASTNode child,
                                       @Nullable Indent indent,
                                       @Nullable Wrap wrap,
                                       @Nullable Alignment alignment,
                                       @Nullable TextRange range) {
    return new XmlBlock(child, wrap, alignment, myXmlFormattingPolicy, indent, range, isPreserveSpace());
  }

  protected XmlTagBlock createTagBlock(ASTNode child, Indent indent, Wrap wrap, Alignment alignment) {
    return new XmlTagBlock(child, wrap, alignment, myXmlFormattingPolicy, indent != null ? indent : Indent.getNoneIndent(), isPreserveSpace());
  }

  @Nullable
  protected XmlTag findXmlTagAt(ASTNode child, int startOffset) {
    return null; 
  }

  @Nullable
  protected ASTNode createAnotherTreeNode(List<Block> result,
                                          ASTNode child,
                                          PsiElement tag,
                                          Indent indent,
                                          Wrap wrap, Alignment alignment) {
    return null;
  }

  @Nullable
  protected Block createAnotherTreeTagBlock(PsiElement tag, Indent childIndent) {
    return null;
  }

  protected XmlFormattingPolicy createPolicyFor() {
    return myXmlFormattingPolicy;
  }

  private CodeStyleSettings getSettings() {
    return myXmlFormattingPolicy.getSettings();
  }

  @Nullable
  protected XmlTag getAnotherTreeTag(ASTNode child) {
    return null;

  }
  protected boolean isXmlTag(ASTNode child) {
    return isXmlTag(child.getPsi());
  }

  protected boolean isXmlTag(PsiElement psi) {
    return psi instanceof XmlTag;
  }

  protected boolean useMyFormatter(Language myLanguage, Language childLanguage, PsiElement childPsi) {
    if (myLanguage == childLanguage ||
        childLanguage == HTMLLanguage.INSTANCE ||
        childLanguage == XHTMLLanguage.INSTANCE ||
        childLanguage == XMLLanguage.INSTANCE) {
      return true;
    }
    FormattingModelBuilder childFormatter = ContainerUtil.getFirstItem(FormattingModelBuilder.forLanguage(childLanguage));
    return childFormatter == null ||
           childFormatter instanceof DelegatingFormattingModelBuilder &&
           ((DelegatingFormattingModelBuilder)childFormatter).dontFormatMyModel();
  }

  protected boolean isJspxJavaContainingNode(ASTNode child) {
    return false;
  }

  public abstract boolean insertLineBreakBeforeTag();

  public abstract boolean removeLineBreakBeforeTag();

  protected Spacing createDefaultSpace(boolean forceKeepLineBreaks, boolean inText) {
    boolean shouldKeepLineBreaks = getShouldKeepLineBreaks(inText, forceKeepLineBreaks);
    return Spacing.createSpacing(0, Integer.MAX_VALUE, 0, shouldKeepLineBreaks, myXmlFormattingPolicy.getKeepBlankLines());
  }

  private boolean getShouldKeepLineBreaks(boolean inText, boolean forceKeepLineBreaks) {
    if (forceKeepLineBreaks) {
      return true;
    }
    if (inText && myXmlFormattingPolicy.getShouldKeepLineBreaksInText()) {
      return true;
    }
    if (!inText && myXmlFormattingPolicy.getShouldKeepLineBreaks()) {
      return true;
    }
    return false;
  }

  public abstract boolean isTextElement();

  private static final Logger LOG = Logger.getInstance(AbstractXmlBlock.class);

  protected void createJspTextNode(List<Block> localResult, ASTNode child, Indent indent) {
  }

  @Nullable
  protected static ASTNode findChildAfter(ASTNode child, int endOffset) {
    TreeElement fileNode = TreeUtil.getFileElement((TreeElement)child);
    LeafElement leaf = fileNode.findLeafElementAt(endOffset);
    if (leaf != null && leaf.getStartOffset() == endOffset && endOffset > 0) {
      return fileNode.findLeafElementAt(endOffset - 1);
    }
    return leaf;
  }

  public boolean isLeaf() {
    return (isComment(myNode)) ||
           myNode.getElementType() == TokenType.WHITE_SPACE ||
           myNode.getElementType() == XmlTokenType.XML_DATA_CHARACTERS ||
           myNode.getElementType() == XmlTokenType.XML_ATTRIBUTE_VALUE_TOKEN;
  }

  private static  boolean isComment(ASTNode node) {
    PsiElement psiElement = SourceTreeToPsiMap.treeElementToPsi(node);
    if (psiElement instanceof PsiComment) return true;
    ParserDefinition parserDefinition = ParserDefinition.forLanguage(psiElement.getLanguage());
    if (parserDefinition == null) return false;
    TokenSet commentTokens = parserDefinition.getCommentTokens(psiElement.getLanguageVersion());
    return commentTokens.contains(node.getElementType());
  }

  public void setXmlFormattingPolicy(XmlFormattingPolicy xmlFormattingPolicy) {
    myXmlFormattingPolicy = xmlFormattingPolicy;
  }

  protected boolean buildInjectedPsiBlocks(List<Block> result, ASTNode child, Wrap wrap, Alignment alignment, Indent indent) {
    if (myInjectedBlockBuilder.addInjectedBlocks(result, child, wrap, alignment, indent)) {
      return true;
    }

    PsiFile containingFile = child.getPsi().getContainingFile();
    FileViewProvider fileViewProvider = containingFile.getViewProvider();

    if (fileViewProvider instanceof TemplateLanguageFileViewProvider) {
      Language templateLanguage = ((TemplateLanguageFileViewProvider)fileViewProvider).getTemplateDataLanguage();
      PsiElement at = fileViewProvider.findElementAt(child.getStartOffset(), templateLanguage);

      if (at instanceof XmlToken) {
        at = at.getParent();
      }

      // TODO: several comments
      if (at instanceof PsiComment &&
          at.getTextRange().equals(child.getTextRange()) &&
          at.getNode() != child) {
        return buildInjectedPsiBlocks(result, at.getNode(), wrap, alignment, indent);
      }
    }

    return false;
  }

  public boolean isCDATAStart() {
    return myNode.getElementType() == XmlTokenType.XML_CDATA_START;
  }

  public boolean isCDATAEnd() {
    return myNode.getElementType() == XmlTokenType.XML_CDATA_END;
  }

  public static boolean containsWhiteSpacesOnly(ASTNode node) {
    WhiteSpaceFormattingStrategy strategy =  WhiteSpaceFormattingStrategyFactory.getStrategy(node.getPsi().getLanguage());
    String nodeText = node.getText();
    int length = nodeText.length();
    return strategy.check(nodeText, 0, length) >= length;
  }

}
