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
package consulo.xml.psi.impl.source.xml;

import consulo.util.concurrent.coroutine.Coroutine;
import consulo.navigation.NavigationResult;
import consulo.navigation.NavigationRequest;
import consulo.navigation.NavigateOptions;
import consulo.language.psi.util.EditSourceUtil;
import consulo.annotation.access.RequiredReadAction;
import org.jspecify.annotations.Nullable;

import consulo.document.util.TextRange;
import consulo.language.ast.ASTNode;
import consulo.language.impl.psi.SourceTreeToPsiMap;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiFile;
import consulo.xml.psi.impl.source.parsing.xml.DtdParsing;
import consulo.xml.language.psi.IXmlLeafElementType;
import consulo.xml.language.psi.XmlAttributeValue;
import consulo.xml.language.psi.XmlElement;
import consulo.xml.language.psi.XmlElementContentSpec;
import consulo.xml.language.psi.XmlElementType;
import consulo.xml.language.psi.XmlEntityDecl;
import consulo.xml.language.psi.XmlEntityRef;
import consulo.xml.language.psi.XmlFile;
import consulo.xml.language.psi.XmlToken;
import com.intellij.xml.util.XmlUtil;
import consulo.language.psi.ElementManipulators;
import consulo.language.psi.PsiNamedElement;
import consulo.navigation.Navigatable;
import consulo.language.util.IncorrectOperationException;

/**
 * @author mike
 */
public class XmlEntityDeclImpl extends XmlElementImpl implements XmlEntityDecl, XmlElementType
{
	public XmlEntityDeclImpl()
	{
		super(XML_ENTITY_DECL);
	}

	@Override
	public PsiElement getNameElement()
	{
		for(ASTNode e = getFirstChildNode(); e != null; e = e.getTreeNext())
		{
			if(e instanceof XmlTokenImpl)
			{
				XmlTokenImpl xmlToken = (XmlTokenImpl) e;

				if(xmlToken.getTokenType() == XML_NAME)
				{
					return xmlToken;
				}
			}
		}

		return null;
	}

	@Override
	public XmlAttributeValue getValueElement()
	{
		if(isInternalReference())
		{
			for(ASTNode e = getFirstChildNode(); e != null; e = e.getTreeNext())
			{
				if(e.getElementType() == XML_ATTRIBUTE_VALUE)
				{
					return (XmlAttributeValue) SourceTreeToPsiMap.treeElementToPsi(e);
				}
			}
		}
		else
		{
			for(ASTNode e = getLastChildNode(); e != null; e = e.getTreePrev())
			{
				if(e.getElementType() == XML_ATTRIBUTE_VALUE)
				{
					return (XmlAttributeValue) SourceTreeToPsiMap.treeElementToPsi(e);
				}
			}
		}

		return null;
	}

	@Override
	public String getName()
	{
		PsiElement nameElement = getNameElement();
		return nameElement != null ? nameElement.getText() : "";
	}

	@Override
	public PsiElement setName(String name) throws IncorrectOperationException
	{
		PsiElement nameElement = getNameElement();

		if(nameElement != null)
		{
			return ElementManipulators.getManipulator(nameElement).handleContentChange(nameElement, new TextRange(0, nameElement.getTextLength()), name);
		}
		return null;
	}

	@Override
	public PsiElement parse(PsiFile baseFile, EntityContextType contextType, XmlEntityRef originalElement)
	{
		PsiElement dep = DEPENDING_ELEMENT.get(getParent());
		PsiElement dependsOnElement = getValueElement(dep instanceof PsiFile ? (PsiFile) dep : baseFile);
		String value = null;
		if(dependsOnElement instanceof XmlAttributeValue)
		{
			XmlAttributeValue attributeValue = (XmlAttributeValue) dependsOnElement;
			value = attributeValue.getValue();
		}
		else if(dependsOnElement instanceof PsiFile)
		{
			PsiFile file = (PsiFile) dependsOnElement;
			value = file.getText();
		}

		if(value == null)
		{
			return null;
		}

		DtdParsing dtdParsing = new DtdParsing(value, XML_ELEMENT_DECL, contextType, baseFile);
		PsiElement generated = dtdParsing.parse().getPsi().getFirstChild();
		if(contextType == EntityContextType.ELEMENT_CONTENT_SPEC && generated instanceof XmlElementContentSpec)
		{
			generated = generated.getFirstChild();
		}
		setDependsOnElement(generated, dependsOnElement);
		return setOriginalElement(generated, originalElement);
	}

	private PsiElement setDependsOnElement(PsiElement generated, PsiElement dependsOnElement)
	{
		PsiElement e = generated;
		while(e != null)
		{
			e.putUserData(DEPENDING_ELEMENT, dependsOnElement);
			e = e.getNextSibling();
		}
		return generated;
	}

	private PsiElement setOriginalElement(PsiElement element, PsiElement valueElement)
	{
		PsiElement e = element;
		while(e != null)
		{
			e.putUserData(INCLUDING_ELEMENT, (XmlElement) valueElement);
			e = e.getNextSibling();
		}
		return element;
	}

	@Nullable
	private PsiElement getValueElement(PsiFile baseFile)
	{
		XmlAttributeValue attributeValue = getValueElement();
		if(isInternalReference())
		{
			return attributeValue;
		}

		if(attributeValue != null)
		{
			String value = attributeValue.getValue();
			if(value != null)
			{
				XmlFile xmlFile = XmlUtil.findNamespaceByLocation(baseFile, value);
				if(xmlFile != null)
				{
					return xmlFile;
				}

				int i = XmlUtil.getPrefixLength(value);
				if(i > 0)
				{
					return XmlUtil.findNamespaceByLocation(baseFile, value.substring(i));
				}
			}
		}

		return null;
	}

	@Override
	public boolean isInternalReference()
	{
		for(ASTNode e = getFirstChildNode(); e != null; e = e.getTreeNext())
		{
			if(e.getElementType() instanceof IXmlLeafElementType)
			{
				XmlToken token = (XmlToken) SourceTreeToPsiMap.treeElementToPsi(e);
				if(token.getTokenType() == XML_DOCTYPE_PUBLIC || token.getTokenType() == XML_DOCTYPE_SYSTEM)
				{
					return false;
				}
			}
		}

		return true;
	}

	@Override
	public PsiElement getNavigationElement()
	{
		return getNameElement();
	}

	@Override
	public int getTextOffset()
	{
		PsiElement name = getNameElement();
		return name != null ? name.getTextOffset() : super.getTextOffset();
	}

	@Override
	@RequiredReadAction
	public NavigateOptions calcNavigateOptions()
	{
		if(isPhysical())
		{
			return super.calcNavigateOptions();
		}
		PsiNamedElement psiNamedElement = XmlUtil.findRealNamedElement(this);
		return NavigateOptions.of(psiNamedElement != null);
	}

	@Override
	public Coroutine<NavigationRequest, NavigationResult> navigateAsync()
	{
		return XmlNavigations.readThenNavigate(() ->
		{
			if(!isValid())
			{
				return null;
			}
			if(isPhysical())
			{
				return EditSourceUtil.getDescriptor(this);
			}
			return (Navigatable) XmlUtil.findRealNamedElement(this);
		});
	}
}
