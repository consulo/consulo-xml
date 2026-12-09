/*
 * Copyright 2000-2016 JetBrains s.r.o.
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
package consulo.xml.psi.impl.source.xml;

import com.intellij.xml.XmlExtension;
import com.intellij.xml.XmlNamespaceHelper;
import com.intellij.xml.XmlTagNameProvider;
import com.intellij.xml.index.XmlNamespaceIndex;
import com.intellij.xml.index.XsdNamespaceBuilder;
import com.intellij.xml.util.XmlUtil;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.access.RequiredWriteAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.application.util.function.Processors;
import consulo.codeEditor.Editor;
import consulo.document.Document;
import consulo.document.RangeMarker;
import consulo.language.editor.AutoPopupController;
import consulo.language.editor.completion.lookup.InsertionContext;
import consulo.language.editor.completion.lookup.LookupElement;
import consulo.language.editor.completion.lookup.LookupElementBuilder;
import consulo.language.editor.completion.lookup.PrioritizedLookupElement;
import consulo.language.psi.PsiDocumentManager;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.language.psi.meta.PsiPresentableMetaData;
import consulo.language.psi.scope.EverythingGlobalScope;
import consulo.language.psi.scope.GlobalSearchScope;
import consulo.language.psi.stub.FileBasedIndex;
import consulo.logging.Logger;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import consulo.xml.codeInsight.completion.XmlTagInsertHandler;
import consulo.xml.descriptor.XmlElementDescriptor;
import consulo.xml.language.psi.XmlFile;
import consulo.xml.language.psi.XmlTag;
import consulo.xml.language.psi.XmlToken;
import consulo.xml.language.psi.XmlTokenType;
import consulo.xml.psi.impl.source.html.dtd.HtmlElementDescriptorImpl;

import java.util.*;
import java.util.function.Predicate;

@ExtensionImpl
public class DefaultXmlTagNameProvider implements XmlTagNameProvider {
    private static final Logger LOG = Logger.getInstance(DefaultXmlTagNameProvider.class);

    @Override
    @RequiredReadAction
    public void addTagNameVariants(List<LookupElement> elements, XmlTag tag, String prefix) {
        List<String> namespaces;
        if (prefix.isEmpty()) {
            namespaces = new ArrayList<>(Arrays.asList(tag.knownNamespaces()));
            namespaces.add(XmlUtil.EMPTY_URI); // empty namespace
        }
        else {
            namespaces = new ArrayList<>(Collections.singletonList(tag.getNamespace()));
        }
        PsiFile psiFile = tag.getContainingFile();
        XmlExtension xmlExtension = XmlExtension.getExtension(psiFile);
        List<String> nsInfo = new ArrayList<>();
        List<XmlElementDescriptor> variants = TagNameVariantCollector.getTagDescriptors(tag, namespaces, nsInfo);

        if (variants.isEmpty() && psiFile instanceof XmlFile && ((XmlFile) psiFile).getRootTag() == tag) {
            getRootTagsVariants(tag, elements);
            return;
        }

        Set<String> visited = new HashSet<>();
        for (int i = 0; i < variants.size(); i++) {
            XmlElementDescriptor descriptor = variants.get(i);
            String qName = descriptor.getName(tag);
            if (!visited.add(qName)) {
                continue;
            }
            if (!prefix.isEmpty() && qName.startsWith(prefix + ":")) {
                qName = qName.substring(prefix.length() + 1);
            }

            PsiElement declaration = descriptor.getDeclaration();
            if (declaration != null && !declaration.isValid()) {
                LOG.error(descriptor + " contains invalid declaration: " + declaration);
            }
            LookupElementBuilder lookupElement =
                declaration == null ? LookupElementBuilder.create(qName) : LookupElementBuilder.create(declaration, qName);
            int separator = qName.indexOf(':');
            if (separator > 0) {
                lookupElement = lookupElement.withLookupString(qName.substring(separator + 1));
            }
            String ns = nsInfo.get(i);
            if (StringUtil.isNotEmpty(ns)) {
                lookupElement = lookupElement.withTypeText(ns, true);
            }
            if (descriptor instanceof PsiPresentableMetaData) {
                lookupElement = lookupElement.withIcon(((PsiPresentableMetaData) descriptor).getIcon());
            }
            if (xmlExtension.useXmlTagInsertHandler()) {
                lookupElement = lookupElement.withInsertHandler(XmlTagInsertHandler.INSTANCE);
            }
            lookupElement = lookupElement.withCaseSensitivity(!(descriptor instanceof HtmlElementDescriptorImpl));
            elements.add(PrioritizedLookupElement.withPriority(lookupElement, separator > 0 ? 0 : 1));
        }
    }

    private static List<LookupElement> getRootTagsVariants(final XmlTag tag, final List<LookupElement> elements) {
        elements.add(LookupElementBuilder.create("?xml version=\"1.0\" encoding=\"\" ?>")
            .withPresentableText("<?xml version=\"1.0\" encoding=\"\" ?>")
            .withInsertHandler((context, item) -> {
                int offset = context.getEditor().getCaretModel().getOffset();
                context.getEditor().getCaretModel().moveToOffset(offset - 4);
                AutoPopupController.getInstance(context.getProject()).scheduleAutoPopup(context.getEditor());
            }));
        FileBasedIndex fbi = FileBasedIndex.getInstance();
        Collection<String> result = new ArrayList<>();
        Predicate<String> processor = Processors.cancelableCollectProcessor(result);
        fbi.processAllKeys(XmlNamespaceIndex.NAME, processor, tag.getProject());

        GlobalSearchScope scope = new EverythingGlobalScope();
        for (final String ns : result) {
            if (ns.startsWith("file://")) {
                continue;
            }
            fbi.processValues(
                XmlNamespaceIndex.NAME,
                ns,
                null,
                new FileBasedIndex.ValueProcessor<>() {
                    @Override
                    public boolean process(VirtualFile file, XsdNamespaceBuilder value) {
                        List<String> tags = value.getRootTags();
                        for (String s : tags) {
                            elements.add(LookupElementBuilder.create(s).withTypeText(ns).withInsertHandler(new XmlTagInsertHandler() {
                                @Override
                                @RequiredWriteAction
                                public void handleInsert(InsertionContext context, LookupElement item) {
                                    Editor editor = context.getEditor();
                                    Document document = context.getDocument();
                                    int caretOffset = editor.getCaretModel().getOffset();
                                    RangeMarker caretMarker = document.createRangeMarker(caretOffset, caretOffset);
                                    caretMarker.setGreedyToRight(true);

                                    XmlFile psiFile = (XmlFile) context.getFile();
                                    boolean incomplete = XmlUtil.getTokenOfType(tag, XmlTokenType.XML_TAG_END) == null
                                        && XmlUtil.getTokenOfType(tag, XmlTokenType.XML_EMPTY_ELEMENT_END) == null;
                                    XmlNamespaceHelper.getHelper(psiFile)
                                        .insertNamespaceDeclaration(psiFile, editor, Collections.singleton(ns), null, null);
                                    editor.getCaretModel().moveToOffset(caretMarker.getEndOffset());

                                    XmlTag rootTag = psiFile.getRootTag();
                                    if (incomplete) {
                                        XmlToken token = XmlUtil.getTokenOfType(rootTag, XmlTokenType.XML_EMPTY_ELEMENT_END);
                                        if (token != null) {
                                            token.delete(); // remove tag end added by smart attribute adder :(
                                        }
                                        PsiDocumentManager.getInstance(context.getProject())
                                            .doPostponedOperationsAndUnblockDocument(document);
                                        super.handleInsert(context, item);
                                    }
                                }
                            }));
                        }
                        return true;
                    }
                },
                scope
            );
        }
        return elements;
    }
}
