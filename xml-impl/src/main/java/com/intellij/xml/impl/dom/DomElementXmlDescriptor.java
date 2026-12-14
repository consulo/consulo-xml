/*
 * Copyright 2000-2014 JetBrains s.r.o.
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
package com.intellij.xml.impl.dom;

import consulo.util.concurrent.coroutine.Coroutine;
import consulo.navigation.NavigationResult;
import consulo.navigation.NavigationRequest;
import consulo.navigation.NavigateOptions;
import consulo.navigation.Navigatable;
import consulo.language.pom.PomService;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.project.Project;
import consulo.util.dataholder.Key;
import consulo.util.lang.StringUtil;
import consulo.xml.codeInsight.daemon.impl.analysis.XmlHighlightingAwareElementDescriptor;
import consulo.xml.dom.*;
import consulo.xml.language.XmlName;
import consulo.xml.language.psi.XmlFile;
import consulo.xml.language.psi.XmlTag;
import consulo.xml.dom.reflect.DomChildrenDescription;

import org.jspecify.annotations.Nullable;
import java.lang.annotation.Annotation;
import java.lang.reflect.Type;
import java.util.List;

/**
 * @author mike
 */
public class DomElementXmlDescriptor extends AbstractDomChildrenDescriptor implements XmlHighlightingAwareElementDescriptor {
    private final DomChildrenDescription myChildrenDescription;

    public DomElementXmlDescriptor(DomElement domElement) {
        super(domElement.getManager());
        myChildrenDescription = new MyRootDomChildrenDescription(domElement);
    }

    public DomElementXmlDescriptor(DomChildrenDescription childrenDescription, DomManager manager) {
        super(manager);
        myChildrenDescription = childrenDescription;
    }

    @Override
    public String getDefaultName() {
        return myChildrenDescription.getXmlElementName();
    }

    @Override
    @Nullable
    public PsiElement getDeclaration() {
        return myChildrenDescription.getDeclaration(myManager.getProject());
    }

    @Override
    public String getName(PsiElement context) {
        String name = getDefaultName();
        if (context instanceof XmlTag tag) {
            PsiFile file = tag.getContainingFile();
            DomElement element = myManager.getDomElement(tag);
            if (element == null && tag.getParentTag() != null) {
                element = myManager.getDomElement(tag.getParentTag());
            }
            if (element != null && file instanceof XmlFile && !(myChildrenDescription instanceof MyRootDomChildrenDescription)) {
                String namespace = DomService.getInstance()
                    .getEvaluatedXmlName(element)
                    .evaluateChildName(myChildrenDescription.getXmlName())
                    .getNamespace(tag, (XmlFile)file);
                if (!tag.getNamespaceByPrefix("").equals(namespace)) {
                    String s = tag.getPrefixByNamespace(namespace);
                    if (StringUtil.isNotEmpty(s)) {
                        return s + ":" + name;
                    }
                }
            }
        }

        return name;
    }

    @Override
    public boolean shouldCheckRequiredAttributes() {
        return false;
    }

    private static class MyRootDomChildrenDescription implements DomChildrenDescription {
        private final DomElement myDomElement;

        public MyRootDomChildrenDescription(DomElement domElement) {
            myDomElement = domElement;
        }

        @Override
        public String getName() {
            return getXmlElementName();
        }

        @Override
        public boolean isValid() {
            return true;
        }

        @Override
        public Coroutine<NavigationRequest, NavigationResult> navigateAsync() {
            return Navigatable.noNavigation();
        }

        @Override
        public NavigateOptions calcNavigateOptions() {
            return NavigateOptions.NONE;
        }

        @Override
        public XmlName getXmlName() {
            throw new UnsupportedOperationException("Method getXmlName not implemented in " + getClass());
        }

        @Override
        public String getXmlElementName() {
            return myDomElement.getXmlElementName();
        }

        @Override
        public String getCommonPresentableName(DomNameStrategy strategy) {
            throw new UnsupportedOperationException("Method getCommonPresentableName not implemented in " + getClass());
        }

        @Override
        public String getCommonPresentableName(DomElement parent) {
            throw new UnsupportedOperationException("Method getCommonPresentableName not implemented in " + getClass());
        }

        @Override
        public List<? extends DomElement> getValues(DomElement parent) {
            throw new UnsupportedOperationException("Method getValues not implemented in " + getClass());
        }

        @Override
        public List<? extends DomElement> getStableValues(DomElement parent) {
            throw new UnsupportedOperationException("Method getStableValues not implemented in " + getClass());
        }

        @Override
        public Type getType() {
            throw new UnsupportedOperationException("Method getType not implemented in " + getClass());
        }

        @Override
        public DomNameStrategy getDomNameStrategy(DomElement parent) {
            throw new UnsupportedOperationException("Method getDomNameStrategy not implemented in " + getClass());
        }

        @Override
        public <T> T getUserData(Key<T> key) {
            return null;
        }

        @Override
        public ElementPresentationTemplate getPresentationTemplate() {
            return null;
        }

        @Override
        @Nullable
        public <T extends Annotation> T getAnnotation(Class<T> annotationClass) {
            throw new UnsupportedOperationException("Method getAnnotation not implemented in " + getClass());
        }

        @Override
        @Nullable
        public PsiElement getDeclaration(Project project) {
            return PomService.convertToPsi(project, this);
        }

        @Override
        public DomElement getDomDeclaration() {
            return myDomElement;
        }

        @Override
        public boolean isStubbed() {
            return false;
        }
    }

}
