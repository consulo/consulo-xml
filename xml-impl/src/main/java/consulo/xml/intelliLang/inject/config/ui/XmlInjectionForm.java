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
package consulo.xml.intelliLang.inject.config.ui;

import consulo.configurable.ConfigurationException;
import consulo.disposer.Disposable;
import consulo.language.editor.ui.EditorBox;
import consulo.language.editor.ui.EditorBoxBuilder;
import consulo.language.editor.ui.EditorBoxBuilderFactory;
import consulo.language.editor.ui.EditorComboBox;
import consulo.language.inject.advanced.ui.InjectionAdvancedFields;
import consulo.language.inject.advanced.ui.InjectionForm;
import consulo.language.inject.advanced.ui.InjectionLanguageFields;
import consulo.project.Project;
import consulo.ui.CheckBox;
import consulo.ui.Component;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.util.FormBuilder;
import consulo.util.lang.StringUtil;
import consulo.xml.XPathSupportProvider;
import consulo.xml.intelliLang.localize.XmlInjectionLocalize;
import consulo.xml.intelliLang.inject.config.AbstractTagInjection;
import consulo.xml.intelliLang.inject.config.XmlAttributeInjection;
import consulo.xml.intelliLang.inject.config.XmlTagInjection;
import consulo.xml.javaee.ExternalResourceManager;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.stream.Stream;

/**
 * The tag or the attribute an injection belongs to.
 *
 * @author VISTALL
 * @since 2026-12-28
 */
public final class XmlInjectionForm implements InjectionForm<AbstractTagInjection> {
    /**
     * A local name, which is a regular expression, and a namespace.
     */
    private static final class NameFields {
        private final EditorBox myNameBox;
        private final EditorComboBox myNamespaceBox;

        @RequiredUIAccess
        private NameFields(Project project, String name, String namespace) {
            myNameBox = InjectionAdvancedFields.createPatternBox(project, name, false);
            myNamespaceBox = project.getApplication().getInstance(EditorBoxBuilderFactory.class)
                .create(project)
                .text(namespace)
                .buildComboBox();
            myNamespaceBox.setItems(getNamespaces());
        }

        private static List<String> getNamespaces() {
            return Stream.of(ExternalResourceManager.getInstance().getResourceUrls(null, true)).sorted().distinct().toList();
        }

        private String getName() {
            return StringUtil.notNullize(myNameBox.getValue());
        }

        private String getNamespace() {
            return StringUtil.notNullize(myNamespaceBox.getValue());
        }
    }

    private final InjectionLanguageFields myLanguageFields;
    private final @Nullable NameFields myAttributeFields;
    private final NameFields myTagFields;
    private final @Nullable CheckBox mySubTagsBox;
    private final InjectionAdvancedFields myAdvancedFields;
    private final EditorBox myXPathBox;

    @RequiredUIAccess
    public XmlInjectionForm(Project project, AbstractTagInjection injection) {
        myLanguageFields = new InjectionLanguageFields(project, injection);
        myAttributeFields = injection instanceof XmlAttributeInjection attributeInjection
            ? new NameFields(project, attributeInjection.getAttributeName(), attributeInjection.getAttributeNamespace())
            : null;
        myTagFields = new NameFields(project, injection.getTagName(), injection.getTagNamespace());
        mySubTagsBox = injection instanceof XmlTagInjection
            ? CheckBox.create(XmlInjectionLocalize.injectionFormSubTags(), injection.isApplyToSubTagTexts())
            : null;
        myAdvancedFields = new InjectionAdvancedFields(project, injection);

        EditorBoxBuilder xpathBuilder = project.getApplication().getInstance(EditorBoxBuilderFactory.class)
            .create(project)
            .text(injection.getXPathCondition());
        // there is no use in the language when nothing can evaluate the condition
        XPathSupportProvider xpathSupport = XPathSupportProvider.findProvider();
        if (xpathSupport != null) {
            xpathBuilder.language(xpathSupport.getLanguage());
            // the functions of the platform, like file-type(), are known only with the context
            xpathBuilder.customizePsiFile(xpathSupport::attachContext);
        }
        myXPathBox = xpathBuilder.build();
    }

    @RequiredUIAccess
    @Override
    public Component createComponent(Disposable uiDisposable) {
        FormBuilder builder = FormBuilder.create();
        myLanguageFields.addTo(builder);
        if (myAttributeFields != null) {
            builder.addLabeled(XmlInjectionLocalize.injectionFormAttributeName(), myAttributeFields.myNameBox);
            builder.addLabeled(XmlInjectionLocalize.injectionFormAttributeNamespace(), myAttributeFields.myNamespaceBox);
        }
        builder.addLabeled(XmlInjectionLocalize.injectionFormTagName(), myTagFields.myNameBox);
        builder.addLabeled(XmlInjectionLocalize.injectionFormTagNamespace(), myTagFields.myNamespaceBox);
        builder.addLabeled(XmlInjectionLocalize.injectionFormXpath(), myXPathBox);
        myAdvancedFields.addTo(builder);
        if (mySubTagsBox != null) {
            builder.addBottom(mySubTagsBox);
        }
        return builder.build();
    }

    @RequiredUIAccess
    @Override
    public void apply(AbstractTagInjection injection) throws ConfigurationException {
        myAdvancedFields.apply(injection);
        myLanguageFields.apply(injection);
        if (myAttributeFields != null && injection instanceof XmlAttributeInjection attributeInjection) {
            attributeInjection.setAttributeName(myAttributeFields.getName());
            attributeInjection.setAttributeNamespace(myAttributeFields.getNamespace());
        }
        injection.setTagName(myTagFields.getName());
        injection.setTagNamespace(myTagFields.getNamespace());
        injection.setXPathCondition(StringUtil.notNullize(myXPathBox.getValue()));
        if (mySubTagsBox != null) {
            injection.setApplyToSubTagTexts(mySubTagsBox.getValueOrError());
        }
    }
}
