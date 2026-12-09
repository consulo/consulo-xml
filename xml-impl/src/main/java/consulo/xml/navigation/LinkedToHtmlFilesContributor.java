/*
 * Copyright 2000-2012 JetBrains s.r.o.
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
package consulo.xml.navigation;

import com.intellij.xml.util.HtmlLinkUtil;
import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.psi.*;
import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlAttributeValue;
import consulo.xml.language.psi.XmlFile;

import java.util.Set;

/**
 * @author Eugene.Kudelevsky
 */
@ExtensionImpl
public class LinkedToHtmlFilesContributor extends RelatedToHtmlFilesContributor {
    @Override
    @RequiredReadAction
    public void fillRelatedFiles(XmlFile xmlFile, Set<PsiFile> resultSet) {
        HtmlLinkUtil.processLinks(
            xmlFile,
            tag -> {
                XmlAttribute attribute = tag.getAttribute("href");
                if (attribute == null) {
                    return true;
                }

                XmlAttributeValue link = attribute.getValueElement();
                if (link == null) {
                    return true;
                }

                for (PsiReference reference : link.getReferences()) {
                    if (reference instanceof PsiPolyVariantReference polyRef) {
                        ResolveResult[] results = polyRef.multiResolve(false);

                        for (ResolveResult result : results) {
                            PsiElement resolvedElement = result.getElement();
                            if (resolvedElement instanceof PsiFile) {
                                resultSet.add((PsiFile) resolvedElement);
                            }
                        }
                    }
                    else if (reference.resolve() instanceof PsiFile file) {
                        resultSet.add(file);
                    }
                }
                return true;
            }
        );
    }

    @Override
    public String getGroupName() {
        return "Linked files";
    }
}
