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
package consulo.xml.intelliLang.inject.xml;

import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.inject.advanced.*;
import consulo.language.inject.advanced.ui.InjectionForm;
import consulo.language.pattern.*;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiLanguageInjectionHost;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.project.Project;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.util.lang.StringUtil;
import consulo.util.lang.ref.SimpleReference;
import consulo.xml.intelliLang.localize.XmlInjectionLocalize;
import consulo.xml.intelliLang.inject.config.AbstractTagInjection;
import consulo.xml.intelliLang.inject.config.XmlAttributeInjection;
import consulo.xml.intelliLang.inject.config.XmlTagInjection;
import consulo.xml.intelliLang.inject.config.ui.XmlInjectionForm;
import consulo.xml.language.psi.*;
import consulo.xml.language.psi.pattern.XmlPatterns;
import org.jdom.Element;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * @author Gregory.Shrago
 */
@ExtensionImpl
public class XmlLanguageInjectionSupport extends AbstractLanguageInjectionSupport {
    public static final String XML_SUPPORT_ID = "xml";

    private static boolean isMine(PsiLanguageInjectionHost host) {
        if (host instanceof XmlAttributeValue) {
            PsiElement p = host.getParent();
            if (p instanceof XmlAttribute attr) {
                String s = attr.getName();
                return !(s.equals("xmlns") || s.startsWith("xmlns:"));
            }
        }
        else if (host instanceof XmlText text) {
            XmlTag tag = text.getParentTag();
            return tag != null/* && tag.getValue().getTextElements().length == 1 && tag.getSubTags().length == 0*/;
        }
        return false;
    }

    @Override
    public String getId() {
        return XML_SUPPORT_ID;
    }

    @Override
    public Class[] getPatternClasses() {
        return new Class[]{XmlPatterns.class};
    }

    @Override
    public boolean isApplicableTo(PsiLanguageInjectionHost host) {
        return host instanceof XmlElement;
    }

    @Nullable
    @Override
    @RequiredReadAction
    public BaseInjection findCommentInjection(PsiElement host, @Nullable SimpleReference<PsiElement> commentRef) {
        if (host instanceof XmlAttributeValue) {
            return null;
        }
        return InjectorUtils.findCommentInjection(host instanceof XmlText ? host.getParent() : host, getId(), commentRef);
    }

    @Override
    @RequiredUIAccess
    public boolean addInjectionInPlace(Language language, PsiLanguageInjectionHost psiElement) {
        if (!isMine(psiElement)) {
            return false;
        }
        String id = language.getID();
        if (psiElement instanceof XmlAttributeValue attrValue) {
            return doInjectInAttributeValue(attrValue, id);
        }
        else if (psiElement instanceof XmlText text) {
            return doInjectInXmlText(text, id);
        }
        return false;
    }

    @Override
    @RequiredUIAccess
    public boolean removeInjectionInPlace(PsiLanguageInjectionHost host) {
        return removeInjection(host);
    }

    @Override
    @RequiredUIAccess
    public boolean removeInjection(PsiElement host) {
        Project project = host.getProject();
        Configuration configuration = Configuration.getProjectInstance(project);
        List<BaseInjection> injections = collectInjections(host, configuration);
        if (injections.isEmpty()) {
            return false;
        }
        List<BaseInjection> newInjections = new ArrayList<>();
        for (BaseInjection injection : injections) {
            BaseInjection newInjection = injection.copy();
            newInjection.setPlaceEnabled(null, false);
            if (InjectorUtils.canBeRemoved(newInjection)) {
                continue;
            }
            newInjections.add(newInjection);
        }
        configuration.replaceInjectionsWithUndo(project, newInjections, injections, Collections.<PsiElement>emptyList());
        return true;
    }

    @Override
    @RequiredUIAccess
    public boolean editInjectionInPlace(PsiLanguageInjectionHost host) {
        if (!isMine(host)) {
            return false;
        }
        Project project = host.getProject();
        Configuration configuration = Configuration.getProjectInstance(project);
        List<BaseInjection> injections = collectInjections(host, configuration);
        if (injections.isEmpty()) {
            return false;
        }
        BaseInjection originalInjection = injections.get(0);
        editInjection(project, configuration, originalInjection);
        return true;
    }

    @RequiredUIAccess
    private static void editInjection(Project project, Configuration configuration, BaseInjection injection) {
        InjectionEditorService.getInstance().edit(null, project, injection, false, project::isDisposed).whenComplete((newInjection, error) -> {
            if (error == null) {
                configuration.replaceInjectionsWithUndo(project, List.of(newInjection), List.of(injection), List.of());
            }
        });
    }

    @Nullable
    private static AbstractTagInjection createFrom(BaseInjection injection) {
        if (injection.getInjectionPlaces().length == 0 || injection.getInjectionPlaces().length > 1) {
            return null;
        }

        AbstractTagInjection result;
        InjectionPlace place = injection.getInjectionPlaces()[0];
        ElementPattern<PsiElement> rootPattern = place.getElementPattern();
        ElementPatternCondition<PsiElement> rootCondition = rootPattern.getCondition();
        Class<PsiElement> elementClass = rootCondition.getInitialCondition().getAcceptedClass();
        if (XmlAttribute.class.equals(elementClass)) {
            result = new XmlAttributeInjection().copyFrom(injection);
        }
        else if (XmlTag.class.equals(elementClass)) {
            result = new XmlTagInjection().copyFrom(injection);
        }
        else {
            return null;
        }
        result.setInjectionPlaces(InjectionPlace.EMPTY_ARRAY);
        for (PatternCondition<? super PsiElement> condition : rootCondition.getConditions()) {
            String value = extractValue(condition);
            if ("withLocalName".equals(condition.getDebugMethodName())) {
                if (value == null) {
                    return null;
                }
                if (result instanceof XmlAttributeInjection attrInjection) {
                    attrInjection.setAttributeName(value);
                }
                else {
                    result.setTagName(value);
                }
            }
            else if ("withNamespace".equals(condition.getDebugMethodName())) {
                if (value == null) {
                    return null;
                }
                if (result instanceof XmlAttributeInjection attrInjection) {
                    attrInjection.setAttributeNamespace(value);
                }
                else {
                    result.setTagNamespace(value);
                }
            }
            else if (result instanceof XmlAttributeInjection
                && ("withParent".equals(condition.getDebugMethodName()) || "inside".equals(condition.getDebugMethodName()))
                && condition instanceof PatternConditionPlus patternConditionPlus) {
                ElementPattern<?> insidePattern = patternConditionPlus.getValuePattern();
                if (!XmlTag.class.equals(insidePattern.getCondition().getInitialCondition().getAcceptedClass())) {
                    return null;
                }
                for (PatternCondition<?> insideCondition : insidePattern.getCondition().getConditions()) {
                    String tagValue = extractValue(insideCondition);
                    if (tagValue == null) {
                        return null;
                    }
                    if ("withLocalName".equals(insideCondition.getDebugMethodName())) {
                        result.setTagName(tagValue);
                    }
                    else if ("withNamespace".equals(insideCondition.getDebugMethodName())) {
                        result.setTagNamespace(tagValue);
                    }
                }
            }
            else {
                return null;
            }
        }
        result.generatePlaces();
        return result;
    }

    @Nullable
    private static String extractValue(PatternCondition<?> condition) {
        if (!(condition instanceof PatternConditionPlus patternConditionPlus)) {
            return null;
        }
        ElementPattern valuePattern = patternConditionPlus.getValuePattern();
        ElementPatternCondition<?> rootCondition = valuePattern.getCondition();
        if (!String.class.equals(rootCondition.getInitialCondition().getAcceptedClass())) {
            return null;
        }
        if (rootCondition.getConditions().size() != 1) {
            return null;
        }
        if (!(rootCondition.getConditions().get(0) instanceof ValuePatternCondition<?> valuePatternCondition)) {
            return null;
        }
        Collection<?> values = valuePatternCondition.getValues();
        if (values.size() == 1) {
            return values.iterator().next() instanceof String strValue ? strValue : null;
        }
        else if (!values.isEmpty()) {
            for (Object value : values) {
                if (!(value instanceof String)) {
                    return null;
                }
            }
            //noinspection unchecked
            return StringUtil.join(values, "|");
        }
        return null;
    }

    @Override
    public BaseInjection createInjection(Element element) {
        if (element.getName().equals(XmlAttributeInjection.class.getSimpleName())) {
            return new XmlAttributeInjection();
        }
        else if (element.getName().equals(XmlTagInjection.class.getSimpleName())) {
            return new XmlTagInjection();
        }
        return new AbstractTagInjection();
    }

    @RequiredUIAccess
    private static boolean doInjectInXmlText(XmlText host, String languageId) {
        XmlTag tag = host.getParentTag();
        if (tag != null) {
            XmlTagInjection injection = new XmlTagInjection();
            injection.setInjectedLanguageId(languageId);
            injection.setTagName(tag.getLocalName());
            injection.setTagNamespace(tag.getNamespace());
            injection.generatePlaces();
            doEditInjection(host.getProject(), injection);
            return true;
        }
        return false;
    }

    /**
     * Shows the injection there is for the place already, or the new one.
     */
    @RequiredUIAccess
    private static void doEditInjection(Project project, AbstractTagInjection template) {
        Configuration configuration = InjectorUtils.getEditableInstance(project);
        BaseInjection originalInjection = configuration.findExistingInjection(template);
        if (originalInjection != null) {
            editInjection(project, configuration, originalInjection);
            return;
        }

        InjectionEditorService.getInstance().showDialog(null, project, template).whenComplete((injection, error) -> {
            if (error == null) {
                configuration.replaceInjectionsWithUndo(project, List.of(injection), List.of(), List.of());
            }
        });
    }

    @RequiredUIAccess
    private static boolean doInjectInAttributeValue(XmlAttributeValue host, String languageId) {
        XmlAttribute attribute = PsiTreeUtil.getParentOfType(host, XmlAttribute.class, true);
        XmlTag tag = attribute == null ? null : attribute.getParent();
        if (tag != null) {
            XmlAttributeInjection injection = new XmlAttributeInjection();
            injection.setInjectedLanguageId(languageId);
            injection.setAttributeName(attribute.getLocalName());
            injection.setAttributeNamespace(attribute.getNamespace());
            injection.setTagName(tag.getLocalName());
            injection.setTagNamespace(tag.getNamespace());
            injection.generatePlaces();
            doEditInjection(host.getProject(), injection);
            return true;
        }
        return false;
    }

    private static List<BaseInjection> collectInjections(PsiElement host, Configuration configuration) {
        List<BaseInjection> result = new ArrayList<>();
        PsiElement element = host instanceof XmlText text ? text.getParentTag() :
            host instanceof XmlAttributeValue ? host.getParent() : host;
        for (BaseInjection injection : configuration.getInjections(XML_SUPPORT_ID)) {
            if (injection.acceptsPsiElement(element)) {
                result.add(injection);
            }
        }
        return result;
    }

    @Override
    public List<InjectionTemplate> getTemplates() {
        return List.of(
            new InjectionTemplate(XmlInjectionLocalize.injectionTemplateTag(), PlatformIconGroup.nodesTag(), XmlTagInjection::new),
            new InjectionTemplate(
                XmlInjectionLocalize.injectionTemplateAttribute(),
                PlatformIconGroup.nodesAnnotationtype(),
                XmlAttributeInjection::new
            )
        );
    }

    @Override
    @RequiredUIAccess
    public InjectionForm<?> createForm(Project project, BaseInjection injection) {
        return injection instanceof XmlTagInjection || injection instanceof XmlAttributeInjection
            ? new XmlInjectionForm(project, (AbstractTagInjection) injection)
            : super.createForm(project, injection);
    }

    @Override
    @RequiredReadAction
    public BaseInjection startEditing(Project project, BaseInjection injection) {
        AbstractTagInjection xmlInjection = createFrom(injection);
        return xmlInjection == null ? super.startEditing(project, injection) : xmlInjection;
    }

    @Override
    @RequiredReadAction
    public BaseInjection finishEditing(Project project, BaseInjection edited, @Nullable BaseInjection original) {
        return edited instanceof XmlTagInjection || edited instanceof XmlAttributeInjection
            ? new AbstractTagInjection().copyFrom(edited)
            : super.finishEditing(project, edited, original);
    }

    @Override
    public @Nullable String getHelpId(BaseInjection injection) {
        if (injection instanceof XmlTagInjection) {
            return "reference.settings.injection.language.injection.settings.xml.tag";
        }
        if (injection instanceof XmlAttributeInjection) {
            return "reference.settings.injection.language.injection.settings.xml.attribute";
        }
        return super.getHelpId(injection);
    }
}
