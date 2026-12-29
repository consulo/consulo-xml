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
package consulo.xml.javaee;

import consulo.annotation.component.ExtensionImpl;
import consulo.configurable.Configurable;
import consulo.configurable.ProjectConfigurable;
import consulo.configurable.SimpleConfigurable;
import consulo.configurable.StandardConfigurableIds;
import consulo.disposer.Disposable;
import consulo.localize.LocalizeValue;
import consulo.project.Project;
import consulo.ui.CheckBox;
import consulo.ui.Component;
import consulo.ui.ComponentItemRenderer;
import consulo.ui.HorizontalAlignment;
import consulo.ui.InputBoxBuilder;
import consulo.ui.Table;
import consulo.ui.TableItemEditor;
import consulo.ui.TextAttribute;
import consulo.ui.UIAccess;
import consulo.ui.ValueComponent;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnActionEvent;
import consulo.ui.ex.action.CommonShortcuts;
import consulo.ui.ex.toolbar.AddAction;
import consulo.ui.ex.toolbar.DownMoveAction;
import consulo.ui.ex.toolbar.EditAction;
import consulo.ui.ex.toolbar.RemoveAction;
import consulo.ui.ex.toolbar.ToolbarDecoratorBuilderFactory;
import consulo.ui.ex.toolbar.UpMoveAction;
import consulo.ui.layout.DockLayout;
import consulo.ui.layout.LabeledLayout;
import consulo.ui.layout.LabeledLayoutStyle;
import consulo.ui.layout.SplitLayoutPosition;
import consulo.ui.layout.TwoComponentSplitLayout;
import consulo.ui.model.FlatDataModel;
import consulo.ui.model.MutableFlatDataModel;
import consulo.util.io.FileUtil;
import consulo.util.lang.StringUtil;
import consulo.xml.localize.XmlLocalize;
import jakarta.inject.Inject;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;

@ExtensionImpl
public class ExternalResourceConfigurable extends SimpleConfigurable<ExternalResourceConfigurable.UI>
    implements ProjectConfigurable, Configurable.NoScroll {

    private static final int PROJECT_COLUMN_WIDTH = 80;
    private static final int URI_LENGTH = 50;

    /**
     * What a resource is stored by. The same uri can be mapped in the project and in the application.
     */
    private record ResourceKey(String uri, boolean shared) {
    }

    private static final class ResourceRow {
        private String myUri;
        private String myLocation;
        private boolean myShared;
        private boolean myFound;

        private ResourceRow(String uri, String location, boolean shared) {
            myShared = shared;
            set(uri, location);
        }

        /**
         * @param location system independent
         */
        private void set(String uri, String location) {
            myUri = uri;
            myLocation = location;
            myFound = MapExternalResourceDialog.findFile(location) != null;
        }

        private ResourceKey getKey() {
            return new ResourceKey(myUri, myShared);
        }
    }

    private static final class IgnoredRow {
        private String myUri;

        private IgnoredRow(String uri) {
            myUri = uri;
        }
    }

    private static class ProjectEditor implements TableItemEditor<ResourceRow, Boolean> {
        @Override
        @RequiredUIAccess
        public ValueComponent<Boolean> createComponent(ResourceRow row) {
            return CheckBox.create(LocalizeValue.empty(), !row.myShared);
        }

        @Override
        @RequiredUIAccess
        public void commit(ResourceRow row, @Nullable Boolean value) {
            row.myShared = !Boolean.TRUE.equals(value);
        }
    }

    static class UI implements Supplier<Component> {
        private final Project myProject;

        private final MutableFlatDataModel<ResourceRow> myResources = FlatDataModel.of(List.of());
        private final Table<ResourceRow> myResourcesTable;

        private final MutableFlatDataModel<IgnoredRow> myIgnored = FlatDataModel.of(List.of());
        private final Table<IgnoredRow> myIgnoredTable;

        private final HtmlLanguageLevelForm myHtmlLanguageLevelForm = new HtmlLanguageLevelForm();
        /**
         * The doctype as the form gives it back after a reset, it may be spelled in another way than the stored one.
         */
        private String mySavedDoctype = "";

        private final DockLayout myLayout;

        @RequiredUIAccess
        private UI(Project project, Disposable uiDisposable) {
            myProject = project;

            myResourcesTable = createResourcesTable();
            myIgnoredTable = createIgnoredTable();

            TwoComponentSplitLayout tables = TwoComponentSplitLayout.create(SplitLayoutPosition.VERTICAL);
            tables.setFirstComponent(LabeledLayout.create(
                XmlLocalize.labelEditExternalResourceConfigureExternalResources(),
                decorate(myResourcesTable, myResources, this::addResource, this::editResource, uiDisposable),
                LabeledLayoutStyle.NO_INDENT
            ));
            tables.setSecondComponent(LabeledLayout.create(
                XmlLocalize.labelEditExternalResourceConfigureIgnoredResources(),
                decorate(myIgnoredTable, myIgnored, this::addIgnored, this::editIgnored, uiDisposable),
                LabeledLayoutStyle.NO_INDENT
            ));
            tables.setProportion(50);

            myLayout = DockLayout.create();
            myLayout.center(tables);
            myLayout.bottom(myHtmlLanguageLevelForm.getContentPanel());
        }

        @Override
        public Component get() {
            return myLayout;
        }

        @RequiredUIAccess
        private Table<ResourceRow> createResourcesTable() {
            Table<ResourceRow> table = Table.create(myResources);
            table.setSpeedSearchConverter(row -> row.myUri);
            table.addColumn(XmlLocalize.columnNameEditExternalResourceUri(), row -> row.myUri);
            table.addColumn(XmlLocalize.columnNameEditExternalResourceLocation(), row -> FileUtil.toSystemDependentName(row.myLocation))
                .setRenderer((presentation, item, row) -> presentation.append(
                    StringUtil.notNullize(item.getValue()),
                    row.myFound ? TextAttribute.REGULAR : TextAttribute.ERROR
                ));
            table.addColumn(XmlLocalize.columnNameEditExternalResourceProject(), row -> !row.myShared)
                .setWidth(PROJECT_COLUMN_WIDTH)
                .setResizable(false)
                .setHorizontalAlignment(HorizontalAlignment.CENTER)
                .setRenderer(ComponentItemRenderer.reusable(
                    () -> CheckBox.create(LocalizeValue.empty()),
                    (checkBox, item) -> checkBox.setValue(Boolean.TRUE.equals(item.getValue()))
                ))
                .setEditor(new ProjectEditor());
            return table;
        }

        @RequiredUIAccess
        private Table<IgnoredRow> createIgnoredTable() {
            Table<IgnoredRow> table = Table.create(myIgnored);
            table.setSpeedSearchConverter(row -> row.myUri);
            table.addColumn(XmlLocalize.columnNameEditExternalResourceUri(), row -> row.myUri);
            return table;
        }

        @RequiredUIAccess
        private static <R> Component decorate(
            Table<R> table,
            MutableFlatDataModel<R> rows,
            @RequiredUIAccess Runnable adder,
            @RequiredUIAccess Consumer<R> editor,
            Disposable uiDisposable
        ) {
            table.setAllowMultipleSelect(true);
            table.addDoubleClickListener(event -> {
                R row = event.getValue();
                if (row != null) {
                    editor.accept(row);
                }
            });

            EditAction<R> editAction = new EditAction<>() {
                @Override
                @RequiredUIAccess
                protected void doEdit(R row, AnActionEvent e) {
                    editor.accept(row);
                }
            };
            editAction.registerCustomShortcutSet(CommonShortcuts.ENTER, table, uiDisposable);

            RemoveAction<R> removeAction = new RemoveAction<>() {
                @Override
                @RequiredUIAccess
                public void actionPerformed(AnActionEvent e) {
                    remove(table, rows, getSelectedValues(e));
                }
            };
            removeAction.registerCustomShortcutSet(RemoveAction.SHORTCUTS, table, uiDisposable);

            return ToolbarDecoratorBuilderFactory.getInstance()
                .create(table)
                .addOrReplaceAction(new AddAction<R>() {
                    @Override
                    @RequiredUIAccess
                    protected void doAdd(AnActionEvent e) {
                        adder.run();
                    }
                })
                .addOrReplaceAction(removeAction)
                .addOrReplaceAction(editAction)
                .disableAction(UpMoveAction.class)
                .disableAction(DownMoveAction.class)
                .build();
        }

        @RequiredUIAccess
        private static <R> void remove(Table<R> table, MutableFlatDataModel<R> rows, List<R> toRemove) {
            int index = toRemove.stream().mapToInt(rows::indexOf).min().orElse(-1);
            if (index < 0) {
                return;
            }

            for (R row : List.copyOf(toRemove)) {
                rows.remove(row);
            }

            int size = rows.getSize();
            if (size > 0) {
                select(table, rows.get(Math.min(index, size - 1)));
            }
        }

        @RequiredUIAccess
        private static <R> void select(Table<R> table, R row) {
            table.deselectAll();
            table.select(row);
            table.scrollTo(row);
        }

        @RequiredUIAccess
        private void addResource() {
            MapExternalResourceDialog.showAsync(myResourcesTable, myProject, null, null, null).whenCompleteAsync((mapping, error) -> {
                if (error != null) {
                    return;
                }

                ResourceRow row = null;
                ResourceKey key = new ResourceKey(mapping.uri(), false);
                for (ResourceRow candidate : myResources) {
                    if (candidate.getKey().equals(key)) {
                        row = candidate;
                        break;
                    }
                }

                if (row == null) {
                    row = new ResourceRow(mapping.uri(), mapping.location(), false);
                    myResources.add(row);
                }
                else {
                    row.set(mapping.uri(), mapping.location());
                    myResources.update(row);
                }
                select(myResourcesTable, row);
            }, UIAccess.current());
        }

        @RequiredUIAccess
        private void editResource(ResourceRow row) {
            MapExternalResourceDialog.showAsync(myResourcesTable, myProject, null, row.myUri, row.myLocation)
                .whenCompleteAsync((mapping, error) -> {
                    if (error == null) {
                        row.set(mapping.uri(), mapping.location());
                        myResources.update(row);
                    }
                }, UIAccess.current());
        }

        @RequiredUIAccess
        private void addIgnored() {
            enterIgnoredUri("", uri -> {
                IgnoredRow row = null;
                for (IgnoredRow candidate : myIgnored) {
                    if (candidate.myUri.equals(uri)) {
                        row = candidate;
                        break;
                    }
                }

                if (row == null) {
                    row = new IgnoredRow(uri);
                    myIgnored.add(row);
                }
                select(myIgnoredTable, row);
            });
        }

        @RequiredUIAccess
        private void editIgnored(IgnoredRow row) {
            enterIgnoredUri(row.myUri, uri -> {
                row.myUri = uri;
                myIgnored.update(row);
            });
        }

        @RequiredUIAccess
        private void enterIgnoredUri(String initialUri, @RequiredUIAccess Consumer<String> consumer) {
            InputBoxBuilder.text()
                .title(XmlLocalize.dialogTitleExternalResource())
                .text(XmlLocalize.labelEditExternalResourceUri())
                .setupComponent(textBox -> textBox.setVisibleLength(URI_LENGTH))
                .value(initialUri)
                .showAsync(myIgnoredTable)
                .whenCompleteAsync((uri, error) -> {
                    if (error == null && uri != null && !uri.isBlank()) {
                        consumer.accept(uri.trim());
                    }
                }, UIAccess.current());
        }

        /**
         * The last row wins when a uri is there twice.
         */
        private Map<ResourceKey, String> getResources() {
            Map<ResourceKey, String> resources = new HashMap<>();
            for (ResourceRow row : myResources) {
                resources.put(row.getKey(), row.myLocation);
            }
            return resources;
        }

        private Set<String> getIgnored() {
            Set<String> ignored = new TreeSet<>();
            for (IgnoredRow row : myIgnored) {
                ignored.add(row.myUri);
            }
            return ignored;
        }

        private boolean isDoctypeModified() {
            return !myHtmlLanguageLevelForm.getDoctype().equals(mySavedDoctype);
        }

        @RequiredUIAccess
        private void reset(ExternalResourceManagerEx manager) {
            List<ResourceRow> resources = new ArrayList<>();
            getSavedResources(manager, myProject).forEach((key, location) -> resources.add(new ResourceRow(
                key.uri(),
                location,
                key.shared()
            )));
            resources.sort(Comparator.<ResourceRow, String>comparing(row -> row.myUri).thenComparing(row -> !row.myShared));
            myResources.replaceAll(resources);

            List<IgnoredRow> ignored = new ArrayList<>();
            for (String uri : getSavedIgnored(manager)) {
                ignored.add(new IgnoredRow(uri));
            }
            myIgnored.replaceAll(ignored);

            myHtmlLanguageLevelForm.resetFromDoctype(manager.getDefaultHtmlDoctype(myProject));
            mySavedDoctype = myHtmlLanguageLevelForm.getDoctype();
        }
    }

    private final Project myProject;

    @Inject
    public ExternalResourceConfigurable(Project project) {
        myProject = project;
    }

    @Override
    public String getId() {
        return "preferences.externalResources";
    }

    @Override
    public @Nullable String getParentId() {
        return StandardConfigurableIds.EDITOR_GROUP;
    }

    @Override
    public LocalizeValue getDisplayName() {
        return XmlLocalize.displayNameEditExternalResource();
    }

    @Override
    public String getHelpTopic() {
        return "preferences.externalResources";
    }

    /**
     * @return system independent locations
     */
    private static Map<ResourceKey, String> getSavedResources(ExternalResourceManagerEx manager, Project project) {
        Map<ResourceKey, String> resources = new HashMap<>();
        for (String uri : manager.getAvailableUrls()) {
            // the project may map the same uri to another location, so it isn't asked here
            String location = manager.getResourceLocation(uri, (String) null);
            resources.put(new ResourceKey(uri, true), FileUtil.toSystemIndependentName(location));
        }
        for (String uri : manager.getAvailableUrls(project)) {
            String location = manager.getResourceLocation(uri, project);
            resources.put(new ResourceKey(uri, false), FileUtil.toSystemIndependentName(location));
        }
        return resources;
    }

    private static Set<String> getSavedIgnored(ExternalResourceManagerEx manager) {
        return new TreeSet<>(List.of(manager.getIgnoredResources()));
    }

    @Override
    @RequiredUIAccess
    protected UI createPanel(Disposable uiDisposable) {
        return new UI(myProject, uiDisposable);
    }

    private boolean areTablesModified(UI ui) {
        ExternalResourceManagerEx manager = ExternalResourceManagerEx.getInstanceEx();
        return !ui.getResources().equals(getSavedResources(manager, myProject)) || !ui.getIgnored().equals(getSavedIgnored(manager));
    }

    @Override
    @RequiredUIAccess
    protected boolean isModified(UI ui) {
        return ui.isDoctypeModified() || areTablesModified(ui);
    }

    @Override
    @RequiredUIAccess
    protected void apply(UI ui) {
        boolean tablesModified = areTablesModified(ui);
        boolean doctypeModified = ui.isDoctypeModified();
        if (!tablesModified && !doctypeModified) {
            return;
        }

        ExternalResourceManagerEx manager = ExternalResourceManagerEx.getInstanceEx();
        myProject.getApplication().runWriteAction(() -> {
            if (tablesModified) {
                manager.clearAllResources(myProject);

                ui.getResources().forEach((key, location) -> {
                    if (key.shared()) {
                        manager.addResource(key.uri(), location);
                    }
                    else {
                        manager.addResource(key.uri(), location, myProject);
                    }
                });

                for (String uri : ui.getIgnored()) {
                    manager.addIgnoredResource(uri);
                }
            }

            if (doctypeModified) {
                manager.setDefaultHtmlDoctype(ui.myHtmlLanguageLevelForm.getDoctype(), myProject);
            }
        });

        ui.mySavedDoctype = ui.myHtmlLanguageLevelForm.getDoctype();
        if (areTablesModified(ui)) {
            // the uris which are ignored by the plugins can't be removed, they are back
            ui.reset(manager);
        }
    }

    @Override
    @RequiredUIAccess
    protected void reset(UI ui) {
        ui.reset(ExternalResourceManagerEx.getInstanceEx());
    }
}
