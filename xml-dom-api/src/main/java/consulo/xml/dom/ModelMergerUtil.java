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
package consulo.xml.dom;

import consulo.application.util.function.CommonProcessors;
import consulo.util.collection.ContainerUtil;
import consulo.util.lang.reflect.ReflectionUtil;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Predicate;

/**
 * @author peter
 */
public class ModelMergerUtil {
    @SuppressWarnings("unchecked")
    public static <T> @Nullable T getFirstImplementation(T t) {
        T cur = t;
        while (cur instanceof MergedObject) {
            List<T> implementations = ((MergedObject<T>) cur).getImplementations();
            cur = implementations.isEmpty() ? null : implementations.get(0);
        }
        return cur;
    }

    public static <T, V> @Nullable V getImplementation(Class<V> clazz, Collection<T> elements) {
        for (T element : elements) {
            V implementation = getImplementation(element, clazz);
            if (implementation != null) {
                return implementation;
            }
        }
        return null;
    }

    public static <T, V> @Nullable V getImplementation(Class<V> clazz, T... elements) {
        return getImplementation(clazz, Arrays.asList(elements));
    }

    @SuppressWarnings("unchecked")
    public static <T, V> @Nullable V getImplementation(T element, final Class<V> clazz) {
        if (element == null) {
            return null;
        }
        CommonProcessors.FindFirstProcessor<T> processor = new CommonProcessors.FindFirstProcessor<>() {
            @Override
            public boolean test(T t) {
                return !ReflectionUtil.isAssignable(clazz, t.getClass()) || super.test(t);
            }
        };
        new ImplementationProcessor<>(processor, true).test(element);
        return (V) processor.getFoundValue();
    }

    @SuppressWarnings("unchecked")
    public static <T, V> Collection<V> getImplementations(T element, final Class<V> clazz) {
        if (element == null) {
            return Collections.emptyList();
        }
        CommonProcessors.CollectProcessor<T> processor = new CommonProcessors.CollectProcessor<>() {
            @Override
            public boolean test(T t) {
                return !ReflectionUtil.isAssignable(clazz, t.getClass()) || super.test(t);
            }
        };
        new ImplementationProcessor<>(processor, true).test(element);
        return (Collection<V>) processor.getResults();
    }

    @SuppressWarnings("unchecked")
    public static <T> List<T> getImplementations(T element) {
        if (element instanceof MergedObject) {
            MergedObject<T> mergedObject = (MergedObject<T>) element;
            return mergedObject.getImplementations();
        }
        else if (element != null) {
            return Collections.singletonList(element);
        }
        else {
            return Collections.emptyList();
        }
    }

    public static <T> List<T> getFilteredImplementations(T element) {
        if (element == null) {
            return Collections.emptyList();
        }
        CommonProcessors.CollectProcessor<T> processor = new CommonProcessors.CollectProcessor<>(new ArrayList<>());
        new ImplementationProcessor<>(processor, false).test(element);
        return (List<T>) processor.getResults();
    }

    public static <T> Predicate<T> createFilteringProcessor(Predicate<T> processor) {
        return new ImplementationProcessor<>(processor, false);
    }

    public static class ImplementationProcessor<T> implements Predicate<T> {
        private final Predicate<T> myProcessor;
        private final boolean myProcessMerged;

        public ImplementationProcessor(Predicate<T> processor, boolean processMerged) {
            myProcessor = processor;
            myProcessMerged = processMerged;
        }

        @Override
        @SuppressWarnings("unchecked")
        public boolean test(T t) {
            boolean merged = t instanceof MergedObject;
            if ((!merged || myProcessMerged) && !myProcessor.test(t)) {
                return false;
            }
            if (merged && !ContainerUtil.process(((MergedObject<T>) t).getImplementations(), this)) {
                return false;
            }
            return true;
        }
    }
}
