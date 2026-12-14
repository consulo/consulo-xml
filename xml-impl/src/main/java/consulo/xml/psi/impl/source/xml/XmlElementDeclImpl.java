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
package consulo.xml.psi.impl.source.xml;

import consulo.util.concurrent.coroutine.Coroutine;
import consulo.navigation.NavigationResult;
import consulo.navigation.NavigationRequest;
import consulo.navigation.NavigateOptions;
import consulo.language.psi.util.EditSourceUtil;
import consulo.annotation.access.RequiredReadAction;
import com.intellij.xml.util.XmlUtil;
import consulo.language.ast.ASTNode;
import consulo.language.ast.ChildRoleBase;
import consulo.language.ast.IElementType;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiNamedElement;
import consulo.language.psi.PsiReference;
import consulo.language.psi.ReferenceProvidersRegistry;
import consulo.language.psi.meta.MetaDataService;
import consulo.language.psi.meta.PsiMetaData;
import consulo.language.util.IncorrectOperationException;
import consulo.logging.Logger;
import consulo.navigation.Navigatable;
import consulo.xml.language.psi.XmlElementContentSpec;
import consulo.xml.language.psi.XmlElementType;
import consulo.xml.language.psi.XmlChildRole;
import consulo.xml.language.psi.XmlElement;
import consulo.xml.language.psi.XmlElementDecl;


/**
 * @author Mike
 */
public class XmlElementDeclImpl extends XmlElementImpl implements XmlElementDecl, XmlElementType {
  private static final Logger LOG = Logger.getInstance("#XmlElementDeclImpl");

  public XmlElementDeclImpl() {
    super(XML_ELEMENT_DECL);
  }

  public int getChildRole(ASTNode child) {
    LOG.assertTrue(child.getTreeParent() == this);
    IElementType i = child.getElementType();
    if (i == XML_NAME) {
      return XmlChildRole.XML_NAME;
    } else if (i == XML_ELEMENT_CONTENT_SPEC) {
      return XmlChildRole.XML_ELEMENT_CONTENT_SPEC;
    } else {
      return ChildRoleBase.NONE;
    }
  }

  public int getTextOffset() {
    XmlElement name = getNameElement();
    return name != null ? name.getTextOffset() : super.getTextOffset();
  }

  public XmlElement getNameElement() {
    return (XmlElement) findChildByRoleAsPsiElement(XmlChildRole.XML_NAME);
  }

  public XmlElementContentSpec getContentSpecElement() {
    return (XmlElementContentSpec) findChildByRoleAsPsiElement(XmlChildRole.XML_ELEMENT_CONTENT_SPEC);
  }

  public PsiMetaData getMetaData() {
    return MetaDataService.getInstance().getMeta(this);
  }

  public PsiElement setName(String name) throws IncorrectOperationException {
    XmlElementChangeUtil.doNameReplacement(this, getNameElement(), name);

    return null;
  }

  public PsiReference[] getReferences() {
    return ReferenceProvidersRegistry.getReferencesFromProviders(this, XmlElementDecl.class);
  }

  public PsiElement getOriginalElement() {
    if (isPhysical()) return super.getOriginalElement();

    PsiNamedElement element = XmlUtil.findRealNamedElement(this);

    if (element != null) {
      return element;
    }

    return this;
  }

  @Override
  @RequiredReadAction
  public NavigateOptions calcNavigateOptions() {
    if (!isPhysical()) {
      return NavigateOptions.of(getOriginalElement() != this);
    }

    return super.calcNavigateOptions();
  }

  @Override
  public Coroutine<NavigationRequest, NavigationResult> navigateAsync() {
    return XmlNavigations.readThenNavigate(() -> {
      if (!isValid()) {
        return null;
      }
      if (!isPhysical()) {
        PsiElement element = getOriginalElement();

        if (element != this) {
          return (Navigatable) element;
        }
      }

      return EditSourceUtil.getDescriptor(this);
    });
  }

  public String getName() {
    XmlElement xmlElement = getNameElement();
    if (xmlElement != null) return xmlElement.getText();

    return getNameFromEntityRef(this, XML_ELEMENT_DECL_START);
  }

  @Override
  public boolean isEquivalentTo(PsiElement another) {
    if (!(another instanceof XmlElementDecl)) return false;
    PsiElement element1 = this;
    PsiElement element2 = another;
    if (!element1.isPhysical()) element1 = element1.getOriginalElement();
    if (!element2.isPhysical()) element2 = element2.getOriginalElement();

    return element1 == element2;
  }

  public PsiElement getNameIdentifier() {
    return null;
  }

  public PsiElement getNavigationElement() {
    return this;
  }
}
