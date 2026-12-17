/*
 * Copyright 2006 Sascha Weinreuter
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package consulo.xml.intelliLang.inject.xml;

import consulo.annotation.access.RequiredReadAction;
import consulo.document.util.TextRange;
import consulo.language.Language;
import consulo.language.inject.InjectedLanguageManager;
import consulo.language.inject.MultiHostInjector;
import consulo.language.inject.MultiHostRegistrar;
import consulo.language.inject.advanced.*;
import consulo.language.pattern.ElementPattern;
import consulo.language.pattern.PatternValuesIndex;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiElementVisitor;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiLanguageInjectionHost;
import consulo.project.Project;
import consulo.util.lang.StringUtil;
import consulo.util.lang.Trinity;
import consulo.util.lang.ref.SimpleReference;
import consulo.xml.intelliLang.inject.config.AbstractTagInjection;
import consulo.xml.language.psi.*;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.BiPredicate;
import java.util.regex.Pattern;

/**
 * This is the main part of the injection code. The component registers a language injector, the reference provider that
 * supplies completions for language-IDs and regular expression enum-values as well as the Quick Edit action.
 * <p/>
 * The injector obtains the static injection configuration for each XML tag, attribute or String literal and also
 * dynamically computes the prefix/suffix for the language fragment from binary expressions.
 * <p/>
 * It also tries to deal with the "glued token" problem by removing or adding whitespace to the prefix/suffix.
 */
public abstract class XmlLanguageInjector implements MultiHostInjector {
    private final Configuration myConfiguration;
    private volatile Trinity<Long, Pattern, Collection<String>> myXmlIndex;
    private final LanguageInjectionSupport mySupport;

    public XmlLanguageInjector(Project project) {
        myConfiguration = Configuration.getProjectInstance(project);
        mySupport = InjectorUtils.findNotNullInjectionSupport(XmlLanguageInjectionSupport.XML_SUPPORT_ID);
    }

    @Override
    @RequiredReadAction
    public void injectLanguages(MultiHostRegistrar registrar, PsiElement host) {
        XmlElement xmlElement = (XmlElement) host;
        if (!isInIndex(xmlElement)) {
            return;
        }
        SortedSet<TextRange> ranges = new TreeSet<>(InjectorUtils.RANGE_COMPARATOR);
        PsiFile containingFile = xmlElement.getContainingFile();
        SimpleReference<Boolean> unparsableRef = SimpleReference.create();
        getInjectedLanguage(
            xmlElement,
            unparsableRef,
            (language, list) -> {
                for (Trinity<PsiLanguageInjectionHost, InjectedLanguage, TextRange> trinity : list) {
                    if (ranges.contains(trinity.third.shiftRight(trinity.first.getTextRange().getStartOffset()))) {
                        return true;
                    }
                }
                for (Trinity<PsiLanguageInjectionHost, InjectedLanguage, TextRange> trinity : list) {
                    PsiLanguageInjectionHost injectionHost = trinity.first;
                    if (injectionHost.getContainingFile() != containingFile) {
                        continue;
                    }
                    TextRange textRange = trinity.third;
                    ranges.add(textRange.shiftRight(injectionHost.getTextRange().getStartOffset()));
                }
                InjectorUtils.registerInjection(language, list, containingFile, registrar);
                InjectorUtils.registerSupport(mySupport, true, list.get(0).getFirst(), language);
                if (Boolean.TRUE.equals(unparsableRef.get())) {
                    InjectorUtils.putInjectedFileUserData(host, language, InjectedLanguageManager.FRANKENSTEIN_INJECTION, Boolean.TRUE);
                }
                return true;
            }
        );
    }

    void getInjectedLanguage(
        PsiElement place,
        SimpleReference<Boolean> unparsableRef,
        BiPredicate<Language, List<Trinity<PsiLanguageInjectionHost, InjectedLanguage, TextRange>>> processor
    ) {
        if (place instanceof XmlTag xmlTag) {
            List<BaseInjection> injections = myConfiguration.getInjections(XmlLanguageInjectionSupport.XML_SUPPORT_ID);
            //noinspection ForLoopReplaceableByForEach
            for (int i = 0, injectionsSize = injections.size(); i < injectionsSize; i++) {
                BaseInjection injection = injections.get(i);
                if (injection.acceptsPsiElement(xmlTag)) {
                    Language language = InjectedLanguage.findLanguageById(injection.getInjectedLanguageId());
                    if (language == null) {
                        continue;
                    }
                    boolean separateFiles = !injection.isSingleFile() && StringUtil.isNotEmpty(injection.getValuePattern());

                    List<Trinity<PsiLanguageInjectionHost, InjectedLanguage, TextRange>> result = new ArrayList<>();

                    xmlTag.acceptChildren(new PsiElementVisitor() {
                        @Override
                        @RequiredReadAction
                        public void visitElement(PsiElement element) {
                            if (element instanceof XmlText text) {
                                if (text.getTextLength() == 0) {
                                    return;
                                }
                                List<TextRange> list = injection.getInjectedArea(element);
                                InjectedLanguage l = InjectedLanguage.create(
                                    injection.getInjectedLanguageId(),
                                    injection.getPrefix(),
                                    injection.getSuffix(),
                                    false
                                );
                                for (TextRange textRange : list) {
                                    result.add(Trinity.create((PsiLanguageInjectionHost) element, l, textRange));
                                }
                            }
                            else if (element instanceof XmlTag) {
                                if (!separateFiles) {
                                    unparsableRef.set(Boolean.TRUE);
                                }
                                if (injection instanceof AbstractTagInjection tagInjection && tagInjection.isApplyToSubTagTexts()) {
                                    element.acceptChildren(this);
                                }
                            }
                        }
                    });
                    if (!result.isEmpty()) {
                        if (separateFiles) {
                            for (Trinity<PsiLanguageInjectionHost, InjectedLanguage, TextRange> trinity : result) {
                                processor.test(language, Collections.singletonList(trinity));
                            }
                        }
                        else {
                            processor.test(language, result);
                        }
                    }
                    if (injection.isTerminal()) {
                        break;
                    }
                }
            }
        }
        else if (place instanceof XmlAttributeValue value && place.getParent() instanceof XmlAttribute attribute) {
            //if (value == null) return;
            // Check that we don't inject anything into embedded (e.g. JavaScript) content:
            // XmlToken: "
            // JSEmbeddedContent
            // XmlToken "

            // Actually IDEA shouldn't ask for injected languages at all in this case.
            PsiElement[] children = value.getChildren();
            if (!(children.length >= 3 && children[1] instanceof XmlToken t && t.getTokenType() == XmlTokenType.XML_ATTRIBUTE_VALUE_TOKEN)) {
                return;
            }

            List<BaseInjection> injections = myConfiguration.getInjections(XmlLanguageInjectionSupport.XML_SUPPORT_ID);
            //noinspection ForLoopReplaceableByForEach
            for (int i = 0, size = injections.size(); i < size; i++) {
                BaseInjection injection = injections.get(i);
                if (injection.acceptsPsiElement(attribute)) {
                    Language language = InjectedLanguage.findLanguageById(injection.getInjectedLanguageId());
                    if (language == null) {
                        continue;
                    }
                    boolean separateFiles = !injection.isSingleFile() && StringUtil.isNotEmpty(injection.getValuePattern());

                    List<TextRange> ranges = injection.getInjectedArea(value);
                    if (ranges.isEmpty()) {
                        continue;
                    }
                    List<Trinity<PsiLanguageInjectionHost, InjectedLanguage, TextRange>> result = new ArrayList<>();
                    InjectedLanguage l =
                        InjectedLanguage.create(injection.getInjectedLanguageId(), injection.getPrefix(), injection.getSuffix(), false);
                    for (TextRange textRange : ranges) {
                        result.add(Trinity.create((PsiLanguageInjectionHost) value, l, textRange));
                    }
                    if (separateFiles) {
                        for (Trinity<PsiLanguageInjectionHost, InjectedLanguage, TextRange> trinity : result) {
                            processor.test(language, Collections.singletonList(trinity));
                        }
                    }
                    else {
                        processor.test(language, result);
                    }
                    if (injection.isTerminal()) {
                        break;
                    }
                }
            }
        }
    }

    // NOTE: local name of an xml entity or attribute value should match at least one string in the index
    private boolean isInIndex(XmlElement xmlElement) {
        Trinity<Long, Pattern, Collection<String>> index = getXmlAnnotatedElementsValue();
        if (xmlElement instanceof XmlAttributeValue attributeValue) {
            xmlElement = (XmlElement) attributeValue.getParent();
        }
        XmlTag tag;
        if (xmlElement instanceof XmlAttribute attribute) {
            if (areThereInjectionsWithText(attribute.getLocalName(), index)) {
                return true;
            }
            if (areThereInjectionsWithText(attribute.getValue(), index)) {
                return true;
            }
            //if (areThereInjectionsWithText(attribute.getNamespace(), index)) return false;
            tag = attribute.getParent();
        }
        else if (xmlElement instanceof XmlTag xmlTag) {
            tag = xmlTag;
        }
        else {
            return false;
        }
        if (areThereInjectionsWithText(tag.getLocalName(), index)) {
            return true;
        }
        //if (areThereInjectionsWithText(tag.getNamespace(), index)) return false;
        return false;
    }

    private static boolean areThereInjectionsWithText(String text, Trinity<Long, Pattern, Collection<String>> index) {
        if (text == null) {
            return false;
        }
        if (index.third.contains(text)) {
            return true;
        }
        Pattern pattern = index.second;
        return pattern != null && pattern.matcher(text).matches();
    }

    private Trinity<Long, Pattern, Collection<String>> getXmlAnnotatedElementsValue() {
        Trinity<Long, Pattern, Collection<String>> index = myXmlIndex;
        if (index == null || myConfiguration.getModificationCount() != index.first) {
            Map<ElementPattern<?>, BaseInjection> map = new HashMap<>();
            for (BaseInjection injection : myConfiguration.getInjections(XmlLanguageInjectionSupport.XML_SUPPORT_ID)) {
                for (InjectionPlace place : injection.getInjectionPlaces()) {
                    if (!place.isEnabled() || place.getElementPattern() == null) {
                        continue;
                    }
                    map.put(place.getElementPattern(), injection);
                }
            }
            Collection<String> stringSet = PatternValuesIndex.buildStringIndex(map.keySet());
            index = Trinity.create(myConfiguration.getModificationCount(), buildPattern(stringSet), stringSet);
            myXmlIndex = index;
        }
        return index;
    }

    @Nullable
    private static Pattern buildPattern(Collection<String> stringSet) {
        StringBuilder sb = new StringBuilder();
        for (String s : stringSet) {
            if (!InjectorUtils.isRegexp(s)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('|');
            }
            sb.append("(?:").append(s).append(")");
        }
        return sb.length() == 0 ? null : Pattern.compile(sb.toString());
    }
}
