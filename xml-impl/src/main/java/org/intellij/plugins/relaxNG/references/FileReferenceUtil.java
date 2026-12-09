/*
 * Copyright 2007 Sascha Weinreuter
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.intellij.plugins.relaxNG.references;

import consulo.annotation.access.RequiredReadAction;
import consulo.language.pattern.PsiFilePattern;
import consulo.language.psi.PsiFile;
import consulo.language.psi.PsiFileSystemItem;
import consulo.language.psi.PsiReference;
import consulo.language.psi.path.FileReference;
import consulo.language.psi.path.FileReferenceSet;
import consulo.util.collection.ContainerUtil;
import consulo.virtualFileSystem.fileType.FileType;
import org.jspecify.annotations.Nullable;

import java.util.function.Function;
import java.util.function.Predicate;

import static consulo.xml.language.psi.pattern.XmlPatterns.*;

/**
 * @author sweinreuter
 * @since 2007-08-29
 */
public class FileReferenceUtil {
    public static PsiReference[] restrict(FileReferenceSet set, Predicate<PsiFile> cond) {
        return restrict(set, cond, null);
    }

    public static PsiReference[] restrict(FileReferenceSet set, Predicate<PsiFile> cond, Boolean soft) {
        FileReference[] references = set.getAllReferences();

        return ContainerUtil.map2Array(
            references,
            PsiReference.class,
            (Function<FileReference, PsiReference>) fileReference -> new MyFileReference(fileReference, cond, soft)
        );
    }

    public static Predicate<PsiFile> byType(FileType instance) {
        return new TypeCondition(instance);
    }

    public static Predicate<PsiFile> byNamespace(String ns) {
        return new PatternCondition(xmlFile().withRootTag(xmlTag().withNamespace(string().equalTo(ns))));
    }

    private static class TypeCondition implements Predicate<PsiFile> {
        private final FileType myType;

        public TypeCondition(FileType type) {
            myType = type;
        }

        @Override
        public boolean test(PsiFile file) {
            return file.getFileType() == myType;
        }
    }

    private static class PatternCondition implements Predicate<PsiFile> {
        private final PsiFilePattern myPattern;

        public PatternCondition(PsiFilePattern pattern) {
            myPattern = pattern;
        }

        @Override
        @RequiredReadAction
        public boolean test(PsiFile o) {
            return myPattern.accepts(o);
        }
    }

    private static class MyFileReference extends FileReference {
        private final Predicate<PsiFile> myCond;
        private final Boolean mySoft;

        public MyFileReference(FileReference fileReference, Predicate<PsiFile> cond, @Nullable Boolean soft) {
            super(
                fileReference.getFileReferenceSet(),
                fileReference.getRangeInElement(),
                fileReference.getIndex(),
                fileReference.getCanonicalText()
            );
            myCond = cond;
            mySoft = soft;
        }

        @Override
        public boolean isSoft() {
            return mySoft == null ? super.isSoft() : mySoft;
        }

        @Override
        public PsiFileSystemItem resolve() {
            PsiFileSystemItem result = super.resolve();
            if (result instanceof PsiFile file && !myCond.test(file)) {
                return null;
            }
            return result;
        }

        @Override
        public Object[] getVariants() {
            return ContainerUtil.findAll(
                super.getVariants(),
                o -> {
                    /*if (o instanceof CandidateInfo candidateInfo) {
                        o = candidateInfo.getElement();
                    }*/
                    return match(o, myCond);
                }
            ).toArray();
        }

        private static boolean match(Object o, Predicate<PsiFile> cond) {
            return !(o instanceof PsiFileSystemItem fsItem)
                || fsItem.isDirectory()
                || (o instanceof PsiFile file && cond.test(file));
        }
    }
}
