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
package consulo.xml.javaee;

import com.intellij.xml.config.ConfigFileSearcher;
import com.intellij.xml.config.ConfigFilesTreeModel;
import com.intellij.xml.index.IndexedRelevantResource;
import com.intellij.xml.index.XmlNamespaceIndex;
import com.intellij.xml.index.XsdNamespaceBuilder;
import com.intellij.xml.util.XmlUtil;
import consulo.application.ApplicationPropertiesComponent;
import consulo.disposer.Disposable;
import consulo.disposer.Disposer;
import consulo.fileChooser.FileChooserDescriptor;
import consulo.fileChooser.FileChooserTextBoxBuilder;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiManager;
import consulo.language.util.ModuleUtilCore;
import consulo.module.Module;
import consulo.project.Project;
import consulo.ui.Component;
import consulo.ui.Tab;
import consulo.ui.TextBox;
import consulo.ui.Tree;
import consulo.ui.TreeExecutor;
import consulo.ui.TreeNode;
import consulo.ui.UIAccess;
import consulo.ui.WidthAndHeight;
import consulo.ui.annotation.RequiredUIAccess;
import consulo.ui.ex.action.AnAction;
import consulo.ui.ex.dialog.Dialog;
import consulo.ui.ex.dialog.DialogDescriptor;
import consulo.ui.ex.dialog.DialogService;
import consulo.ui.ex.dialog.DialogValue;
import consulo.ui.ex.tree.ApplicationTreeExecutorFactory;
import consulo.ui.layout.DockLayout;
import consulo.ui.layout.ScrollableLayout;
import consulo.ui.layout.TabbedLayout;
import consulo.ui.layout.VerticalLayout;
import consulo.ui.util.LabeledBuilder;
import consulo.util.collection.ContainerUtil;
import consulo.util.io.FileUtil;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFileManager;
import consulo.virtualFileSystem.util.VirtualFileUtil;
import consulo.xml.localize.XmlLocalize;
import org.jspecify.annotations.Nullable;

import java.nio.file.FileSystems;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Asks for the location of an external resource: one of the known schemas, or any file.
 *
 * @author Dmitry Avdeev
 * @since 2012-07-17
 */
public class MapExternalResourceDialog extends DialogDescriptor {
    /**
     * @param location system independent path
     */
    public record Mapping(String uri, String location) {
    }

    private class SchemaSearcher extends ConfigFileSearcher {
        private SchemaSearcher() {
            super(myFile == null ? null : ModuleUtilCore.findModuleForPsiElement(myFile), myProject);
        }

        @Override
        public Set<PsiFile> search(@Nullable Module module, Project project) {
            Set<PsiFile> files = new HashSet<>();
            PsiManager psiManager = PsiManager.getInstance(project);
            for (IndexedRelevantResource<String, XsdNamespaceBuilder> resource : XmlNamespaceIndex.getAllResources(module, project, null)) {
                ContainerUtil.addIfNotNull(files, psiManager.findFile(resource.getFile()));
            }
            return files;
        }
    }

    private static final String MAP_EXTERNAL_RESOURCE_SELECTED_TAB = "map.external.resource.selected.tab";
    private static final int SCHEMAS_TAB = 0;
    private static final int FILE_TAB = 1;

    private final Project myProject;
    private final @Nullable PsiFile myFile;
    private final String myInitialUri;
    private final @Nullable String myInitialLocation;

    private @Nullable Dialog myDialog;

    private @Nullable TextBox myUriBox;
    private @Nullable TabbedLayout myTabs;
    private @Nullable Tab myFileTab;
    private @Nullable Tree<ConfigFilesTreeModel.Item> mySchemasTree;
    private FileChooserTextBoxBuilder.@Nullable Controller myFileBox;

    private String myUri = "";
    private @Nullable String myLocation;

    /**
     * Taken when the dialog is confirmed, as the components lose their state when it closes.
     */
    private @Nullable Mapping myMapping;

    private MapExternalResourceDialog(Project project, @Nullable PsiFile file, @Nullable String uri, @Nullable String location) {
        super(XmlLocalize.dialogTitleMapExternalResource());
        myProject = project;
        myFile = file;
        myInitialUri = StringUtil.notNullize(uri);
        myInitialLocation = location;
    }

    /**
     * @param file     the file which refers to the resource, if there is one
     * @param location the location the resource has so far
     * @return a future which is failed when the dialog is cancelled
     */
    @RequiredUIAccess
    public static CompletableFuture<Mapping> showAsync(
        @Nullable Component parent,
        Project project,
        @Nullable PsiFile file,
        @Nullable String uri,
        @Nullable String location
    ) {
        MapExternalResourceDialog descriptor = new MapExternalResourceDialog(project, file, uri, location);

        DialogService dialogService = project.getApplication().getInstance(DialogService.class);
        Dialog dialog = parent == null ? dialogService.build(project, descriptor) : dialogService.build(parent, descriptor);
        descriptor.myDialog = dialog;
        return dialog.showAsync().thenApply(value -> descriptor.getMapping());
    }

    /**
     * @param location a path or an url, a path may lead into an archive
     */
    static @Nullable VirtualFile findFile(@Nullable String location) {
        return StringUtil.isEmptyOrSpaces(location) ? null : VirtualFileUtil.findRelativeFile(location.trim(), null);
    }

    @Override
    public WidthAndHeight getInitialSize() {
        return WidthAndHeight.ofFont(50, 35);
    }

    @RequiredUIAccess
    @Override
    public Component createCenterComponent(Disposable uiDisposable) {
        TextBox uriBox = TextBox.create(myInitialUri);
        uriBox.addValueListener(event -> updateState());
        myUriBox = uriBox;

        TreeExecutor executor = myProject.getApplication()
            .getInstance(ApplicationTreeExecutorFactory.class)
            .forBackgroundThreadWithReadAction(uiDisposable);
        Tree<ConfigFilesTreeModel.Item> tree = createSchemasTree(executor, uiDisposable);
        mySchemasTree = tree;

        FileChooserTextBoxBuilder.Controller fileBox = createFileBox(uiDisposable);
        myFileBox = fileBox;

        VerticalLayout filePanel = VerticalLayout.create();
        filePanel.add(LabeledBuilder.filled(XmlLocalize.labelEditExternalResourcePath(), fileBox.getComponent()));

        ApplicationPropertiesComponent properties = ApplicationPropertiesComponent.getInstance();

        TabbedLayout tabs = TabbedLayout.create();
        tabs.addTab(XmlLocalize.mapExternalResourceTabSchemas(), ScrollableLayout.create(tree));
        Tab fileTab = tabs.addTab(XmlLocalize.mapExternalResourceTabFile(), filePanel);
        myTabs = tabs;
        myFileTab = fileTab;
        if (properties.getInt(MAP_EXTERNAL_RESOURCE_SELECTED_TAB, SCHEMAS_TAB) == FILE_TAB) {
            fileTab.select();
        }
        tabs.addSelectListener(event -> {
            properties.setValue(MAP_EXTERNAL_RESOURCE_SELECTED_TAB, Integer.toString(isFileTabSelected() ? FILE_TAB : SCHEMAS_TAB));
            updateState();
        });

        updateState();

        tree.expandAll();
        executor.execute(tree, this::findInitialSchema).whenCompleteAsync((schema, error) -> {
            if (schema != null) {
                selectSchema(tree, fileBox, schema);
            }
        }, UIAccess.current());

        DockLayout layout = DockLayout.create();
        layout.top(LabeledBuilder.filled(XmlLocalize.labelEditExternalResourceUri(), uriBox));
        layout.center(tabs);
        return layout;
    }

    @RequiredUIAccess
    private Tree<ConfigFilesTreeModel.Item> createSchemasTree(TreeExecutor executor, Disposable uiDisposable) {
        Tree<ConfigFilesTreeModel.Item> tree = Tree.create(new ConfigFilesTreeModel(SchemaSearcher::new), executor);
        Disposer.register(uiDisposable, tree.destroyHook());
        tree.setSpeedSearchConverter(node -> {
            ConfigFilesTreeModel.Item item = node.getValue();
            return item == null ? "" : item.getName().get();
        });
        tree.addSelectListener(event -> updateState());
        tree.addDoubleClickListener(event -> {
            ConfigFilesTreeModel.Item item = event.getValue().getValue();
            if (item != null && item.getFile() != null) {
                updateState();
                confirm();
            }
        });
        return tree;
    }

    @RequiredUIAccess
    private FileChooserTextBoxBuilder.Controller createFileBox(Disposable uiDisposable) {
        FileChooserTextBoxBuilder.Controller fileBox = FileChooserTextBoxBuilder.create(myProject)
            .dialogTitle(XmlLocalize.dialogTitleExternalResource())
            .fileChooserDescriptor(new FileChooserDescriptor(true, false, false, false, true, false))
            .uiDisposable(uiDisposable)
            .build();
        fileBox.addPathChosenListener(path -> {
            // the text is only the path inside of the archive
            if (path.getFileSystem() != FileSystems.getDefault()) {
                VirtualFile file = VirtualFileManager.getInstance().findFileByNioPath(path);
                if (file != null) {
                    // from now on the text is a local path again, the next browse starts at the archive
                    fileBox.setFileSystem(null);
                    setFile(fileBox, file.getPath());
                }
            }
        });
        if (myInitialLocation != null) {
            setFile(fileBox, myInitialLocation);
        }
        fileBox.getComponent().addValueListener(event -> updateState());
        return fileBox;
    }

    @RequiredUIAccess
    @Override
    public @Nullable Component getPreferredFocusedComponent() {
        return myInitialUri.isEmpty() || isFileTabSelected() ? myUriBox : mySchemasTree;
    }

    @Override
    public boolean doUpdateOkButtonState() {
        return !myUri.isEmpty() && myLocation != null;
    }

    @RequiredUIAccess
    @Override
    public boolean canHandle(AnAction action, @Nullable DialogValue value) {
        if (isDefaultAction(action)) {
            if (!doUpdateOkButtonState()) {
                return false;
            }
            myMapping = createMapping();
        }
        return true;
    }

    private Mapping createMapping() {
        return new Mapping(myUri, StringUtil.notNullize(myLocation));
    }

    private Mapping getMapping() {
        Mapping mapping = myMapping;
        return mapping == null ? createMapping() : mapping;
    }

    /**
     * Runs under the read lock.
     */
    private @Nullable VirtualFile findInitialSchema() {
        if (myFile != null) {
            PsiFile schema = myFile.isValid() ? XmlUtil.findNamespaceByLocation(myFile, myInitialUri) : null;
            return schema == null ? null : schema.getVirtualFile();
        }
        return findFile(myInitialLocation);
    }

    @RequiredUIAccess
    private static void selectSchema(
        Tree<ConfigFilesTreeModel.Item> tree,
        FileChooserTextBoxBuilder.Controller fileBox,
        VirtualFile schema
    ) {
        if (fileBox.getValue().isEmpty()) {
            setFile(fileBox, schema.getPath());
        }

        TreeNode<ConfigFilesTreeModel.Item> root = tree.getRootNode();
        if (root != null && tree.getSelectedNode() == null) {
            root.findChildDeep(item -> item != null && schema.equals(item.getFile())).whenCompleteAsync((node, error) -> {
                if (node != null && tree.getSelectedNode() == null) {
                    tree.select(node);
                }
            }, UIAccess.current());
        }
    }

    @RequiredUIAccess
    private static void setFile(FileChooserTextBoxBuilder.Controller fileBox, String path) {
        fileBox.setValue(FileUtil.toSystemDependentName(path));
    }

    private boolean isFileTabSelected() {
        return myTabs != null && myFileTab != null && myTabs.getSelectedTab() == myFileTab;
    }

    @RequiredUIAccess
    private void updateState() {
        myUri = myUriBox == null ? "" : StringUtil.notNullize(myUriBox.getValue()).trim();

        VirtualFile file = getSelectedFile();
        myLocation = file == null ? null : FileUtil.toSystemIndependentName(file.getPath());

        updateOkButtonState();
    }

    @RequiredUIAccess
    private @Nullable VirtualFile getSelectedFile() {
        if (isFileTabSelected()) {
            VirtualFile file = myFileBox == null ? null : findFile(myFileBox.getValue());
            return file == null || file.isDirectory() ? null : file;
        }

        TreeNode<ConfigFilesTreeModel.Item> node = mySchemasTree == null ? null : mySchemasTree.getSelectedNode();
        ConfigFilesTreeModel.Item item = node == null ? null : node.getValue();
        return item == null ? null : item.getFile();
    }

    @RequiredUIAccess
    private void confirm() {
        if (myDialog != null && doUpdateOkButtonState()) {
            myMapping = createMapping();
            myDialog.doOkAction(getOkValue());
        }
    }
}
