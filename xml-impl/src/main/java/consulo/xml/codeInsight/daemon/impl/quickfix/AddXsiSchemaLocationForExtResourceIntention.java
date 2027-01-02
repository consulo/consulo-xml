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
package consulo.xml.codeInsight.daemon.impl.quickfix;

import consulo.annotation.access.RequiredReadAction;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.editor.intention.IntentionContext;
import consulo.language.editor.intention.IntentionExample;
import consulo.language.editor.intention.IntentionHolder;
import consulo.language.editor.intention.IntentionTool;
import consulo.localize.LocalizeValue;
import consulo.xml.intention.localize.XmlIntentionLocalize;
import consulo.xml.language.XMLLanguage;
import consulo.xml.language.XmlFileType;
import consulo.xml.localize.XmlLocalize;

import java.util.List;

/**
 * Offers {@link AddXsiSchemaLocationForExtResourceAction} at any place where it is possible, not only for an unresolved reference.
 *
 * @author VISTALL
 * @since 2027-01-02
 */
@ExtensionImpl
public class AddXsiSchemaLocationForExtResourceIntention extends IntentionTool {
    @Override
    public String getId() {
        return "xml.add.xsi.schema.location.for.external.resource";
    }

    @Override
    public LocalizeValue getName() {
        return XmlLocalize.addXsiSchemaLocationForExternalResource();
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
        return XmlIntentionLocalize.addXsiSchemaLocationDescription();
    }

    @Override
    public List<IntentionExample> getExamples() {
        return List.of(new IntentionExample(
            XmlFileType.INSTANCE,
            XmlIntentionLocalize.addXsiSchemaLocationBefore(),
            XmlIntentionLocalize.addXsiSchemaLocationAfter()
        ));
    }

    @Override
    @RequiredReadAction
    public void buildFixes(IntentionContext context, IntentionHolder holder) {
        if (context.editor() != null) {
            holder.registerFix(context.file(), new AddXsiSchemaLocationForExtResourceAction());
        }
    }
}
