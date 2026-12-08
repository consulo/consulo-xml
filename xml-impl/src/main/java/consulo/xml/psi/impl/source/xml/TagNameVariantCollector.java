/*
 * Copyright 2000-2013 JetBrains s.r.o.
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

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.intellij.html.impl.RelaxedHtmlFromSchemaElementDescriptor;
import consulo.util.collection.ContainerUtil;
import consulo.util.lang.StringUtil;
import consulo.language.psi.PsiElement;
import consulo.html.language.psi.HtmlTag;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.xml.language.psi.XmlDocument;
import consulo.xml.language.psi.XmlElement;
import consulo.xml.language.psi.XmlTag;
import consulo.xml.descriptor.XmlElementDescriptor;
import consulo.xml.descriptor.XmlElementDescriptorAwareAboutChildren;
import com.intellij.xml.XmlExtension;
import consulo.xml.descriptor.XmlNSDescriptor;
import com.intellij.xml.impl.schema.AnyXmlElementDescriptor;
import com.intellij.xml.impl.schema.XmlElementDescriptorImpl;
import com.intellij.xml.util.HtmlUtil;
import com.intellij.xml.util.XmlUtil;

public class TagNameVariantCollector
{

	public static List<XmlElementDescriptor> getTagDescriptors(XmlTag element, Collection<String> namespaces, @Nullable List<String> nsInfo)
	{

		XmlElementDescriptor elementDescriptor = null;
		String elementNamespace = element.getNamespacePrefix().isEmpty() ? null : element.getNamespace();

		Map<String, XmlElementDescriptor> descriptorsMap = new HashMap<>();
		PsiElement context = element.getParent();
		PsiElement curElement = element.getParent();

		while(curElement instanceof XmlTag)
		{
			XmlTag declarationTag = (XmlTag) curElement;
			String namespace = declarationTag.getNamespace();

			if(!descriptorsMap.containsKey(namespace))
			{
				XmlElementDescriptor descriptor = declarationTag.getDescriptor();

				if(descriptor != null)
				{
					descriptorsMap.put(namespace, descriptor);
					if(elementDescriptor == null)
					{
						elementDescriptor = descriptor;
						if(elementNamespace == null)
						{
							elementNamespace = namespace;
						}
					}
				}
			}
			curElement = curElement.getContext();
		}

		Set<XmlNSDescriptor> visited = new HashSet<>();
		XmlExtension extension = XmlExtension.getExtension(element.getContainingFile());
		ArrayList<XmlElementDescriptor> variants = new ArrayList<>();
		for(String namespace : namespaces)
		{
			int initialSize = variants.size();
			processVariantsInNamespace(namespace, element, variants, elementDescriptor, elementNamespace, descriptorsMap, visited, context instanceof XmlTag ? (XmlTag) context : element, extension);
			if(nsInfo != null)
			{
				for(int i = initialSize; i < variants.size(); i++)
				{
					XmlElementDescriptor descriptor = variants.get(i);
					nsInfo.add(descriptor instanceof XmlElementDescriptorImpl && !(descriptor instanceof RelaxedHtmlFromSchemaElementDescriptor) ? ((XmlElementDescriptorImpl) descriptor)
							.getNamespaceByContext(element) : namespace);
				}
			}
		}

		boolean hasPrefix = StringUtil.isNotEmpty(element.getNamespacePrefix());
		return ContainerUtil.filter(variants, descriptor ->
		{
			if(descriptor instanceof AnyXmlElementDescriptor)
			{
				return false;
			}
			else if(hasPrefix && descriptor instanceof XmlElementDescriptorImpl && !namespaces.contains(((XmlElementDescriptorImpl) descriptor).getNamespace()))
			{
				return false;
			}
			return true;
		});
	}

	private static void processVariantsInNamespace(String namespace,
                                                   XmlTag element,
                                                   List<XmlElementDescriptor> variants,
                                                   XmlElementDescriptor elementDescriptor,
                                                   String elementNamespace,
                                                   Map<String, XmlElementDescriptor> descriptorsMap,
                                                   Set<XmlNSDescriptor> visited,
                                                   XmlTag parent,
                                                   XmlExtension extension)
	{
		if(descriptorsMap.containsKey(namespace))
		{
			XmlElementDescriptor descriptor = descriptorsMap.get(namespace);

			if(isAcceptableNs(element, elementDescriptor, elementNamespace, namespace))
			{
				for(XmlElementDescriptor containedDescriptor : descriptor.getElementsDescriptors(parent))
				{
					if(containedDescriptor != null)
					{
						variants.add(containedDescriptor);
					}
				}
			}

			if(element instanceof HtmlTag)
			{
				HtmlUtil.addHtmlSpecificCompletions(descriptor, element, variants);
			}
			visited.add(descriptor.getNSDescriptor());
		}
		else
		{
			// Don't use default namespace in case there are other namespaces in scope
			// If there are tags from default namespace they will be handled via
			// their element descriptors (prev if section)
			if(namespace == null)
			{
				return;
			}
			if(namespace.isEmpty() && !visited.isEmpty())
			{
				return;
			}

			XmlNSDescriptor nsDescriptor = getDescriptor(element, namespace, true, extension);
			if(nsDescriptor == null)
			{
				if(!descriptorsMap.isEmpty())
				{
					return;
				}
				nsDescriptor = getDescriptor(element, namespace, false, extension);
			}

			if(nsDescriptor != null && !visited.contains(nsDescriptor) && isAcceptableNs(element, elementDescriptor, elementNamespace, namespace))
			{
				visited.add(nsDescriptor);
				XmlElementDescriptor[] rootElementsDescriptors = nsDescriptor.getRootElementsDescriptors(PsiTreeUtil.getParentOfType(element, XmlDocument.class));

				XmlTag parentTag = extension.getParentTagForNamespace(element, nsDescriptor);
				XmlElementDescriptor parentDescriptor;
				if(parentTag == element.getParentTag())
				{
					parentDescriptor = elementDescriptor;
				}
				else
				{
					assert parentTag != null;
					parentDescriptor = parentTag.getDescriptor();
				}

				for(XmlElementDescriptor candidateDescriptor : rootElementsDescriptors)
				{
					if(candidateDescriptor != null && couldContainDescriptor(parentTag, parentDescriptor, candidateDescriptor, namespace, false))
					{
						variants.add(candidateDescriptor);
					}
				}
			}
		}
	}

	private static XmlNSDescriptor getDescriptor(XmlTag element, String namespace, boolean strict, XmlExtension extension)
	{
		return extension.getNSDescriptor(element, namespace, strict);
	}

	static boolean couldContainDescriptor(XmlTag parentTag, XmlElementDescriptor parentDescriptor, XmlElementDescriptor childDescriptor, String childNamespace, boolean strict)
	{

		if(XmlUtil.nsFromTemplateFramework(childNamespace))
		{
			return true;
		}
		if(parentTag == null)
		{
			return true;
		}
		if(parentDescriptor == null)
		{
			return false;
		}
		XmlTag childTag = parentTag.createChildTag(childDescriptor.getName(), childNamespace, null, false);
		childTag.putUserData(XmlElement.INCLUDING_ELEMENT, parentTag);
		XmlElementDescriptor descriptor = parentDescriptor.getElementDescriptor(childTag, parentTag);
		return descriptor != null && (!strict || !(descriptor instanceof AnyXmlElementDescriptor));
	}

	private static boolean isAcceptableNs(XmlTag element, XmlElementDescriptor elementDescriptor, String elementNamespace, String namespace)
	{
		return !(elementDescriptor instanceof XmlElementDescriptorAwareAboutChildren) || elementNamespace == null || elementNamespace.equals(namespace) || ((XmlElementDescriptorAwareAboutChildren)
				elementDescriptor).allowElementsFromNamespace(namespace, element.getParentTag());
	}

	public static boolean couldContain(XmlTag parent, XmlTag child)
	{
		return couldContainDescriptor(parent, parent.getDescriptor(), child.getDescriptor(), child.getNamespace(), true);
	}
}
