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
package consulo.xml.psi.impl.source.resolve.reference.impl.manipulators;

import consulo.annotation.component.ExtensionImpl;
import consulo.document.util.TextRange;
import consulo.language.psi.AbstractElementManipulator;
import consulo.language.util.IncorrectOperationException;
import consulo.logging.Logger;
import consulo.xml.language.psi.XmlTag;
import consulo.xml.language.psi.XmlTagValue;
import consulo.xml.language.psi.XmlText;

import java.util.Objects;

/**
 * @author Maxim.Mossienko
 */
@ExtensionImpl
public class XmlTagManipulator extends AbstractElementManipulator<XmlTag>
{
	private static final Logger LOG = Logger.getInstance(XmlTagManipulator.class);

	@Override
	public XmlTag handleContentChange(XmlTag tag, TextRange range, String newContent) throws IncorrectOperationException
	{
		StringBuilder replacement = new StringBuilder(tag.getValue().getText());
		int valueOffset = tag.getValue().getTextRange().getStartOffset() - tag.getTextOffset();

		replacement.replace(range.getStartOffset() - valueOffset, range.getEndOffset() - valueOffset, newContent);
		tag.getValue().setEscapedText(replacement.toString());
		return tag;
	}

	@Override
	public TextRange getRangeInElement(XmlTag tag)
	{
		if(tag.getSubTags().length > 0)
		{
			// Text range in tag with subtags is not supported, return empty range, consider making this function nullable.
			return TextRange.EMPTY_RANGE;
		}

		XmlTagValue value = tag.getValue();
		XmlText[] texts = value.getTextElements();
		switch(texts.length)
		{
			case 0:
				TextRange range = value.getTextRange();
				if(range.getStartOffset() <= 0 && range.getEndOffset() <= 0 && tag.getTextOffset() > 0)
				{
					LOG.error("Invalid range for element '%s', text '%s', range '%s', file '%s'".formatted(value.getClass().getName(), value.getText(), range.toString(), Objects.toString(tag.getContainingFile())));
				}
				return range.shiftRight(-tag.getTextOffset());
			case 1:
				return getValueRange(texts[0]);
			default:
				return TextRange.EMPTY_RANGE;
		}
	}

	@Override
	public Class<XmlTag> getElementClass()
	{
		return XmlTag.class;
	}

	private static TextRange getValueRange(XmlText xmlText)
	{
		int offset = xmlText.getStartOffsetInParent();
		String value = xmlText.getValue();
		String trimmed = value.trim();
		int i = value.indexOf(trimmed);
		int start = xmlText.displayToPhysical(i) + offset;
		return trimmed.isEmpty() ? new TextRange(start, start) : new TextRange(start, xmlText.displayToPhysical(i + trimmed.length() - 1) + offset + 1);
	}

	public static TextRange[] getValueRanges(XmlTag tag)
	{
		XmlTagValue value = tag.getValue();
		XmlText[] texts = value.getTextElements();
		if(texts.length == 0)
		{
			return new TextRange[]{value.getTextRange().shiftRight(-tag.getTextOffset())};
		}
		else
		{
			TextRange[] ranges = new TextRange[texts.length];
			for(int i = 0; i < texts.length; i++)
			{
				ranges[i] = getValueRange(texts[i]);
			}
			return ranges;
		}
	}
}
