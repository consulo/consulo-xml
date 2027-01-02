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
package consulo.xml.codeInsight.intentions;

import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.application.Result;
import consulo.language.Language;
import consulo.language.editor.FileModificationService;
import consulo.language.editor.WriteCommandAction;
import consulo.language.editor.intention.ElementIntentionTool;
import consulo.language.editor.intention.IntentionContext;
import consulo.language.editor.intention.IntentionExample;
import consulo.language.editor.localize.CodeInsightLocalize;
import consulo.language.psi.PsiElement;
import consulo.language.psi.PsiManager;
import consulo.language.psi.util.PsiTreeUtil;
import consulo.localize.LocalizeValue;
import consulo.ui.ColorPickerBuilder;
import consulo.ui.Component;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.color.ColorValue;
import consulo.ui.style.StandardColors;
import consulo.ui.util.ColorValueUtil;
import consulo.util.lang.StringUtil;
import consulo.xml.intention.localize.XmlIntentionLocalize;
import consulo.xml.language.XMLLanguage;
import consulo.xml.language.XmlFileType;
import consulo.xml.language.psi.XmlAttribute;
import consulo.xml.language.psi.XmlAttributeValue;
import consulo.xml.language.psi.XmlElementFactory;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * @author Konstantin Bulenkov
 */
@ExtensionImpl
public class XmlChooseColorIntentionAction extends ElementIntentionTool {
    @Override
    public String getId() {
        return "xml.choose.color";
    }

    @Override
    public LocalizeValue getName() {
        return CodeInsightLocalize.intentionColorChooserDialog();
    }

    @Override
    public Language getLanguage() {
        return XMLLanguage.INSTANCE;
    }

    @Override
    public LocalizeValue[] getGroupPath() {
        return new LocalizeValue[0];
    }

    @Override
    public LocalizeValue getDescription() {
        return XmlIntentionLocalize.chooseColorDescription();
    }

    @Override
    public List<IntentionExample> getExamples() {
        return List.of(new IntentionExample(
            XmlFileType.INSTANCE,
            XmlIntentionLocalize.chooseColorBefore(),
            XmlIntentionLocalize.chooseColorAfter()
        ));
    }

    @Override
    @RequiredReadAction
    protected @Nullable LocalizeValue getFixName(IntentionContext context, PsiElement element) {
        PsiElement parent = element.getParent();
        if (parent instanceof XmlAttributeValue attrValue) {
            try {
                return ColorValueUtil.fromHex(attrValue.getValue()) == null ? null : getName();
            }
            catch (Exception ignored) {
            }
        }
        return null;
    }

    @Override
    public boolean startInWriteAction() {
        return false;
    }

    @Override
    @RequiredUIAccess
    protected void applyFix(IntentionContext context, PsiElement element) {
        chooseColor(context.editor().getUIComponent(), element, getName());
    }

    @RequiredUIAccess
    public static void chooseColor(Component editorComponent, PsiElement element, LocalizeValue caption) {
        XmlAttributeValue literal = PsiTreeUtil.getParentOfType(element, XmlAttributeValue.class, false);
        if (literal == null) {
            return;
        }
        String text = StringUtil.unquoteString(literal.getValue());

        ColorValue oldColor;
        try {
            oldColor = ColorValueUtil.fromHex(text);
        }
        catch (NumberFormatException e) {
            oldColor = StandardColors.GRAY;
        }

        ColorValue temp = oldColor;
        ColorPickerBuilder.create()
            .withTitle(caption)
            .withColor(temp)
            .withAlpha()
            .showAsync(editorComponent)
            .whenComplete((colorValue, throwable) -> {
                if (colorValue == null) {
                    return;
                }

                if (!Objects.equals(colorValue, temp)) {
                    if (!FileModificationService.getInstance().preparePsiElementForWrite(element)) {
                        return;
                    }

                    String newText = "#" + ColorValueUtil.toHex(colorValue);
                    PsiManager manager = literal.getManager();
                    XmlAttribute newAttribute =
                        XmlElementFactory.getInstance(manager.getProject()).createXmlAttribute("name", newText);

                    new WriteCommandAction(element.getProject(), caption.get()) {
                        @Override
                        protected void run(Result result) throws Throwable {
                            XmlAttributeValue valueElement = newAttribute.getValueElement();
                            assert valueElement != null;
                            literal.replace(valueElement);
                        }
                    }.execute();
                }
            });
    }
}
