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
package consulo.xml.codeInsight.daemon.impl.analysis;

import consulo.platform.base.icon.PlatformIconGroup;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.popup.BaseListPopupStep;
import consulo.ui.ex.popup.PopupStep;

import java.util.List;
import java.util.function.Consumer;

/**
 * Lets the user choose one of the namespaces, or of their locations.
 *
 * @author VISTALL
 * @since 2027-01-02
 */
class NamespaceListPopupStep extends BaseListPopupStep<String> {
    private final @RequiredUIAccess Consumer<String> myOnChosen;

    /**
     * @param onChosen called on the UI thread after the popup is closed, it is not called if the user cancels
     */
    NamespaceListPopupStep(String title, List<String> namespaces, @RequiredUIAccess Consumer<String> onChosen) {
        super(title, namespaces, PlatformIconGroup.nodesStatic());
        myOnChosen = onChosen;
    }

    @Override
    public PopupStep onChosen(String selectedValue, boolean finalChoice) {
        return doFinalStep(() -> myOnChosen.accept(selectedValue));
    }

    @Override
    public boolean isSpeedSearchEnabled() {
        return true;
    }
}
