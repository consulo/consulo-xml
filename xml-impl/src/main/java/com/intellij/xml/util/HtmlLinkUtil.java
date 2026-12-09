package com.intellij.xml.util;

import consulo.annotation.access.RequiredReadAction;
import consulo.html.language.psi.HtmlTag;
import consulo.language.inject.InjectedLanguageManager;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiLanguageInjectionHost;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.xml.language.psi.*;

import java.util.function.Predicate;

public class HtmlLinkUtil {
    public static final String LINK = "link";

    @RequiredReadAction
    public static void processLinks(XmlFile xhtmlFile, Predicate<XmlTag> tagProcessor) {
        XmlDocument doc = HtmlUtil.getRealXmlDocument(xhtmlFile.getDocument());
        if (doc == null) {
            return;
        }

        XmlTag rootTag = doc.getRootTag();
        if (rootTag == null) {
            return;
        }

        if (LINK.equalsIgnoreCase(rootTag.getName())) {
            tagProcessor.test(rootTag);
        }
        else {
            findLinkStylesheets(rootTag, tagProcessor);
        }
    }

    @RequiredReadAction
    public static void findLinkStylesheets(XmlTag tag, Predicate<XmlTag> tagProcessor) {
        processInjectedContent(tag, tagProcessor);

        for (XmlTag subTag : tag.getSubTags()) {
            findLinkStylesheets(subTag, tagProcessor);
        }

        if (LINK.equalsIgnoreCase(tag.getName())) {
            tagProcessor.test(tag);
        }
    }

    @RequiredReadAction
    public static void processInjectedContent(XmlTag element, Predicate<XmlTag> tagProcessor) {
        PsiLanguageInjectionHost.InjectedPsiVisitor injectedPsiVisitor = (injectedPsi, places) -> {
            if (injectedPsi instanceof XmlFile xmlFile) {
                XmlDocument injectedDocument = xmlFile.getDocument();
                if (injectedDocument != null) {
                    XmlTag rootTag = injectedDocument.getRootTag();
                    if (rootTag != null) {
                        for (PsiElement htmlElement = rootTag; htmlElement != null; htmlElement = htmlElement.getNextSibling()) {
                            if (htmlElement instanceof XmlTag tag) {
                                String tagName = tag.getLocalName();
                                if (htmlElement instanceof HtmlTag || tag.getNamespacePrefix().length() > 0) {
                                    tagName = tagName.toLowerCase();
                                }
                                if (LINK.equalsIgnoreCase(tagName)) {
                                    tagProcessor.test(tag);
                                }
                            }
                        }
                    }
                }
            }
        };

        InjectedLanguageManager injectedLanguageManager = InjectedLanguageManager.getInstance(element.getProject());

        XmlText[] texts = PsiTreeUtil.getChildrenOfType(element, XmlText.class);
        if (texts != null && texts.length > 0) {
            for (XmlText text : texts) {
                for (PsiElement _element : text.getChildren()) {
                    if (_element instanceof PsiLanguageInjectionHost) {
                        injectedLanguageManager.enumerate(_element, injectedPsiVisitor);
                    }
                }
            }
        }

        XmlComment[] comments = PsiTreeUtil.getChildrenOfType(element, XmlComment.class);
        if (comments != null && comments.length > 0) {
            for (XmlComment comment : comments) {
                if (comment instanceof PsiLanguageInjectionHost) {
                    injectedLanguageManager.enumerate(comment, injectedPsiVisitor);
                }
            }
        }
    }
}
