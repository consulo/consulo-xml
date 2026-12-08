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
package consulo.xml.dom.convert;

import consulo.language.psi.ElementManipulator;
import consulo.language.psi.ElementManipulators;
import consulo.language.psi.EmptyResolveMessageProvider;
import consulo.document.util.TextRange;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiPolyVariantReferenceBase;
import consulo.language.psi.PsiReference;
import consulo.language.psi.ResolveResult;
import consulo.localize.LocalizeValue;
import consulo.util.lang.StringUtil;
import consulo.xml.dom.*;

import consulo.xml.language.psi.util.XmlTagUtil;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;

/**
 * @author Sergey.Vasiliev
 * @since 2006-11-13
 */
public abstract class QuotedValueConverter<T> extends ResolvingConverter<T> implements CustomReferenceConverter<T> {

  public static final char[] QUOTE_SIGNS = new char[] {'\'', '\"', '`'};

  protected char[] getQuoteSigns() {
    return QUOTE_SIGNS;
  }

  protected char getQuoteSign(T t, ConvertContext context) {
    return 0;
  }

  @Nullable
  protected abstract T convertString(@Nullable String string, ConvertContext context);

  @Nullable
  protected abstract String convertValue(@Nullable T t, ConvertContext context);

  protected abstract Object[] getReferenceVariants(ConvertContext context, GenericDomValue<T> genericDomValue,
                                                   TextRange rangeInElement);

  protected abstract ResolveResult[] multiResolveReference(@Nullable T t, ConvertContext context);

  protected abstract LocalizeValue buildUnresolvedMessageInner(String value);

  public Collection<? extends T> getVariants(ConvertContext context) {
    return Collections.emptyList();
  }

  public T fromString(String str, ConvertContext context) {
    return convertString(unquote(str, getQuoteSigns()), context);
  }

  public String toString(T ts, ConvertContext context) {
    char delimiter = getQuoteSign(ts, context);
    String s = convertValue(ts, context);
    return delimiter > 0? delimiter + s+ delimiter : s;
  }

  public PsiReference[] createReferences(GenericDomValue<T> genericDomValue,
                                         PsiElement element,
                                         ConvertContext context) {
    String originalValue = genericDomValue.getStringValue();
    if (originalValue == null) return PsiReference.EMPTY_ARRAY;
    String unquotedValue = unquote(originalValue, getQuoteSigns());
    int startOffset = originalValue == unquotedValue? 0 : XmlTagUtil.escapeString(originalValue.substring(0, 1), false).length();
    int endOffset = originalValue == unquotedValue || quotationIsNotClosed(originalValue)? 0 : startOffset;
    ElementManipulator<PsiElement> manipulator = ElementManipulators.getManipulator(element);
    assert manipulator != null : "manipulator not found";
    TextRange range = manipulator.getRangeInElement(element);
    return new PsiReference[]{createPsiReference(element, range.getStartOffset()+startOffset, range.getEndOffset() - endOffset, true, context, genericDomValue, startOffset != endOffset)};
  }

  @Nullable
  public static String unquote(String str) {
    return unquote(str, QUOTE_SIGNS);
  }

  @Nullable
  public static String unquote(String str, char[] quoteSigns) {
    if (str != null && str.length() > 2) {
      char c = str.charAt(0);
      for (char quote : quoteSigns) {
        if (quote == c) {
          return str.substring(1, c == str.charAt(str.length() - 1)? str.length() - 1 : str.length());
        }
      }
    }
    return str;
  }

  public static boolean quotationIsNotClosed(String str) {
    return StringUtil.isNotEmpty(str) && str.charAt(0) != str.charAt(str.length()-1);
  }

  protected PsiReference createPsiReference(PsiElement element,
                                            int start, int end,
                                            boolean isSoft,
                                            ConvertContext context,
                                            GenericDomValue<T> genericDomValue,
                                            boolean badQuotation) {

    return new MyPsiReference(element, new TextRange(start, end), isSoft, context, genericDomValue, badQuotation);
  }

  protected class MyPsiReference extends PsiPolyVariantReferenceBase<PsiElement> implements EmptyResolveMessageProvider {
    protected final ConvertContext myContext;
    protected final GenericDomValue<T> myGenericDomValue;
    private final boolean myBadQuotation;

    public MyPsiReference(PsiElement element, TextRange range, boolean isSoft, ConvertContext context, GenericDomValue<T> genericDomValue,
                          boolean badQuotation) {
      super(element, range, isSoft);
      myContext = context;
      myGenericDomValue = genericDomValue;
      myBadQuotation = badQuotation;
    }

    public ResolveResult[] multiResolve(boolean incompleteCode) {
      if (myBadQuotation) return ResolveResult.EMPTY_ARRAY;
      String value = getValue();
      return multiResolveReference(convertString(value, myContext), myContext);
    }

    public Object[] getVariants() {
      return getReferenceVariants(myContext, myGenericDomValue, getRangeInElement());
    }

    @Override
    public LocalizeValue buildUnresolvedMessage(String s) {
      return myBadQuotation ? LocalizeValue.localizeTODO(DomBundle.message("message.invalid.value.quotation", s)) : buildUnresolvedMessageInner(getValue());
    }
  }
}
