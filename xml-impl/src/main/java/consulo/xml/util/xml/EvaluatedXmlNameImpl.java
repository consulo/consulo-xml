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
package consulo.xml.util.xml;

import consulo.application.util.CachedValue;
import consulo.application.util.CachedValueProvider;
import consulo.application.util.CachedValuesManager;
import consulo.application.util.ConcurrentFactoryMap;
import consulo.util.dataholder.Key;
import consulo.util.lang.Comparing;
import consulo.util.lang.StringUtil;
import consulo.xml.dom.DomFileDescription;
import consulo.xml.dom.DomFileElement;
import consulo.xml.dom.DomManager;
import consulo.xml.dom.EvaluatedXmlName;
import consulo.xml.language.XmlName;
import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlDocument;
import consulo.xml.language.psi.XmlElement;
import consulo.xml.language.psi.XmlFile;
import consulo.xml.language.psi.XmlTag;

import org.jspecify.annotations.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author peter
 */
public class EvaluatedXmlNameImpl implements EvaluatedXmlName
{
	private static final Key<CachedValue<Map<String, List<String>>>> NAMESPACE_PROVIDER_KEY = Key.create("NamespaceProvider");
	private static final Map<EvaluatedXmlNameImpl, EvaluatedXmlNameImpl> ourInterned = new ConcurrentHashMap<EvaluatedXmlNameImpl, EvaluatedXmlNameImpl>();

	private final XmlName myXmlName;
	private final String myNamespaceKey;
	private final boolean myEqualToParent;

	private EvaluatedXmlNameImpl(XmlName xmlName, @Nullable String namespaceKey, boolean equalToParent)
	{
		myXmlName = xmlName;
		myNamespaceKey = namespaceKey;
		myEqualToParent = equalToParent;
	}

	public final String getLocalName()
	{
		return myXmlName.getLocalName();
	}

	public final XmlName getXmlName()
	{
		return myXmlName;
	}

	public final EvaluatedXmlName evaluateChildName(XmlName name)
	{
		String namespaceKey = name.getNamespaceKey();
		boolean equalToParent = Comparing.equal(namespaceKey, myNamespaceKey);
		if(namespaceKey == null)
		{
			namespaceKey = myNamespaceKey;
		}
		return createEvaluatedXmlName(name, namespaceKey, equalToParent);
	}

	public String toString()
	{
		return (myNamespaceKey == null ? "" : myNamespaceKey + " : ") + myXmlName.getLocalName();
	}

	@Override
	public boolean equals(Object o)
	{
		if(this == o)
		{
			return true;
		}
		if(o == null || !(o instanceof EvaluatedXmlNameImpl))
		{
			return false;
		}

		EvaluatedXmlNameImpl that = (EvaluatedXmlNameImpl) o;

		if(myEqualToParent != that.myEqualToParent)
		{
			return false;
		}
		if(myNamespaceKey != null ? !myNamespaceKey.equals(that.myNamespaceKey) : that.myNamespaceKey != null)
		{
			return false;
		}
		if(!myXmlName.equals(that.myXmlName))
		{
			return false;
		}

		return true;
	}

	@Override
	public int hashCode()
	{
		int result = myXmlName.hashCode();
		result = 31 * result + (myNamespaceKey != null ? myNamespaceKey.hashCode() : 0);
		result = 31 * result + (myEqualToParent ? 1 : 0);
		return result;
	}

	public final boolean isNamespaceAllowed(DomFileElement element, String namespace)
	{
		if(myNamespaceKey == null || myEqualToParent)
		{
			return true;
		}
		XmlFile file = element.getFile();
		return isNamespaceAllowed(namespace, getAllowedNamespaces(file));
	}

	private List<String> getAllowedNamespaces(final XmlFile file)
	{
		CachedValue<Map<String, List<String>>> value = file.getUserData(NAMESPACE_PROVIDER_KEY);
		if(value == null)
		{
			file.putUserData(NAMESPACE_PROVIDER_KEY, value = CachedValuesManager.getManager(file.getProject()).createCachedValue(new CachedValueProvider<Map<String, List<String>>>()
			{
				public Result<Map<String, List<String>>> compute()
				{
					Map<String, List<String>> map = ConcurrentFactoryMap.createMap(key -> {
						DomFileDescription<?> description = DomManager.getDomManager(file.getProject()).getDomFileDescription(file);
						if(description == null)
						{
							return Collections.emptyList();
						}
						return description.getAllowedNamespaces(key, file);
					});
					return Result.create(map, file);
				}
			}, false));
		}

		List<String> list = value.getValue().get(myNamespaceKey);
		assert list != null;
		return list;
	}

	private static boolean isNamespaceAllowed(String namespace, List<String> list)
	{
		return list.contains(namespace) || StringUtil.isEmpty(namespace) && list.isEmpty();

	}

	public final boolean isNamespaceAllowed(String namespace, XmlFile file, boolean qualified)
	{
		return myNamespaceKey == null || myEqualToParent && !qualified || isNamespaceAllowed(namespace, getNamespaceList(file));
	}

	public final String getNamespace(XmlElement parentElement, XmlFile file)
	{
		String xmlElementNamespace = getXmlElementNamespace(parentElement);
		if(myNamespaceKey != null && !myEqualToParent)
		{
			List<String> strings = getAllowedNamespaces(file);
			if(!strings.isEmpty() && !strings.contains(xmlElementNamespace))
			{
				return strings.get(0);
			}
		}
		return xmlElementNamespace;
	}

	private static String getXmlElementNamespace(XmlElement parentElement)
	{
		if(parentElement instanceof XmlTag)
		{
			return ((XmlTag) parentElement).getNamespace();
		}
		if(parentElement instanceof XmlAttribute)
		{
			return ((XmlAttribute) parentElement).getNamespace();
		}
		if(parentElement instanceof XmlFile)
		{
			XmlDocument document = ((XmlFile) parentElement).getDocument();
			if(document != null)
			{
				XmlTag tag = document.getRootTag();
				if(tag != null)
				{
					return tag.getNamespace();
				}
			}
			return "";
		}
		throw new AssertionError("Can't get namespace of " + parentElement);
	}

	private List<String> getNamespaceList(XmlFile file)
	{
		return getAllowedNamespaces(file);
	}

	public static EvaluatedXmlNameImpl createEvaluatedXmlName(XmlName xmlName, @Nullable String namespaceKey, boolean equalToParent)
	{
		EvaluatedXmlNameImpl name = new EvaluatedXmlNameImpl(xmlName, namespaceKey, equalToParent);
		EvaluatedXmlNameImpl interned = ourInterned.get(name);
		if(interned != null)
		{
			return interned;
		}
		ourInterned.put(name, name);
		return name;
	}
}
