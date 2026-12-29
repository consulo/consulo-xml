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
package com.intellij.xml.config;

import consulo.language.icon.IconDescriptorUpdaters;
import consulo.language.psi.PsiFile;
import consulo.localize.LocalizeValue;
import consulo.module.Module;
import consulo.platform.base.icon.PlatformIconGroup;
import consulo.ui.TextAttribute;
import consulo.ui.TextItemPresentation;
import consulo.ui.TreeModel;
import consulo.ui.TreeNode;
import consulo.ui.image.Image;
import consulo.util.collection.MultiMap;
import consulo.virtualFileSystem.VirtualFile;
import consulo.virtualFileSystem.VirtualFilePresentation;
import consulo.virtualFileSystem.archive.ArchiveFileSystem;
import consulo.virtualFileSystem.fileType.FileType;
import consulo.xml.localize.XmlLocalize;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Files of a searcher, grouped by their module, archive or directory. The search runs when the tree is built, so the tree has to be
 * created with an executor which takes the read lock.
 */
public class ConfigFilesTreeModel implements TreeModel<ConfigFilesTreeModel.Item> {
    /**
     * A row of the tree, with everything its renderer needs.
     */
    public static final class Item {
        private final LocalizeValue myName;
        private final @Nullable String myPath;
        private final @Nullable Image myIcon;
        private final @Nullable VirtualFile myFile;
        private final List<Item> myChildren;

        private Item(
            LocalizeValue name,
            @Nullable String path,
            @Nullable Image icon,
            @Nullable VirtualFile file,
            List<Item> children
        ) {
            myName = name;
            myPath = path;
            myIcon = icon;
            myFile = file;
            myChildren = children;
        }

        public LocalizeValue getName() {
            return myName;
        }

        /**
         * @return the config file, null when it is a group
         */
        public @Nullable VirtualFile getFile() {
            return myFile;
        }
    }

    private static final Comparator<PsiFile> BY_FILE_NAME = Comparator.comparing(PsiFile::getName);

    private final Supplier<? extends ConfigFileSearcher> mySearcherFactory;

    public ConfigFilesTreeModel(Supplier<? extends ConfigFileSearcher> searcherFactory) {
        mySearcherFactory = searcherFactory;
    }

    @Override
    public void buildChildren(Function<Item, TreeNode<Item>> nodeFactory, @Nullable Item parentValue) {
        List<Item> items = parentValue == null ? search() : parentValue.myChildren;
        for (Item item : items) {
            TreeNode<Item> node = nodeFactory.apply(item);
            node.setLeaf(item.myChildren.isEmpty());
            node.setRenderer(ConfigFilesTreeModel::render);
        }
    }

    private List<Item> search() {
        ConfigFileSearcher searcher = mySearcherFactory.get();
        searcher.search();

        List<Item> items = new ArrayList<>();

        MultiMap<Module, PsiFile> filesByModules = searcher.getFilesByModules();
        List<Module> modules = new ArrayList<>(filesByModules.keySet());
        modules.sort(Comparator.comparing(Module::getName));
        for (Module module : modules) {
            items.add(new Item(
                LocalizeValue.of(module.getName()),
                null,
                PlatformIconGroup.nodesModule(),
                null,
                createModuleItems(filesByModules.get(module))
            ));
        }

        addFileGroups(items, searcher.getJars());
        addFileGroups(items, searcher.getVirtualFiles());
        return items;
    }

    private static List<Item> createModuleItems(Collection<PsiFile> files) {
        MultiMap<FileType, PsiFile> filesByType = new MultiMap<>();
        for (PsiFile file : files) {
            filesByType.putValue(file.getFileType(), file);
        }

        if (filesByType.size() <= 1) {
            return createFileItems(files);
        }

        List<Item> items = new ArrayList<>();
        for (Map.Entry<FileType, Collection<PsiFile>> entry : filesByType.entrySet()) {
            FileType fileType = entry.getKey();
            items.add(new Item(
                XmlLocalize.configFilesTreeFileType(fileType.getDisplayName()),
                null,
                fileType.getIcon(),
                null,
                createFileItems(entry.getValue())
            ));
        }
        return items;
    }

    private static void addFileGroups(List<Item> items, MultiMap<VirtualFile, PsiFile> filesByOwner) {
        List<VirtualFile> owners = new ArrayList<>(filesByOwner.keySet());
        owners.sort(Comparator.comparing(VirtualFile::getName));
        for (VirtualFile owner : owners) {
            items.add(new Item(
                LocalizeValue.of(owner.getName()),
                getPath(owner),
                VirtualFilePresentation.getIcon(owner),
                null,
                createFileItems(filesByOwner.get(owner))
            ));
        }
    }

    private static List<Item> createFileItems(Collection<PsiFile> files) {
        List<PsiFile> sorted = new ArrayList<>(files);
        sorted.sort(BY_FILE_NAME);

        List<Item> items = new ArrayList<>(sorted.size());
        for (PsiFile file : sorted) {
            VirtualFile virtualFile = file.getVirtualFile();
            items.add(new Item(
                LocalizeValue.of(file.getName()),
                virtualFile == null ? null : getPath(virtualFile),
                IconDescriptorUpdaters.getIcon(file, 0),
                virtualFile,
                List.of()
            ));
        }
        return items;
    }

    /**
     * @return the path of the file, inside of its archive if there is one
     */
    private static String getPath(VirtualFile file) {
        String path = file.getPath();
        int index = path.indexOf(ArchiveFileSystem.ARCHIVE_SEPARATOR);
        return index < 0 ? path : path.substring(index + ArchiveFileSystem.ARCHIVE_SEPARATOR.length());
    }

    private static void render(Item item, TextItemPresentation presentation) {
        presentation.withIcon(item.myIcon);
        presentation.append(item.myName);
        if (item.myPath != null) {
            presentation.append(" (" + item.myPath + ")", TextAttribute.GRAYED);
        }
    }
}
