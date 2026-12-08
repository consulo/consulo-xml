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
package consulo.xml.dom.reflect;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.Nullable;

import consulo.util.lang.reflect.ReflectionUtil;
import consulo.util.collection.ArrayUtil;

/**
 * @author peter
 */
public class JavaMethodSignature {
  private final String myMethodName;
  private final Class[] myMethodParameters;

  public JavaMethodSignature(String methodName, Class... methodParameters) {
    myMethodName = methodName;
    myMethodParameters = methodParameters.length == 0 ? ArrayUtil.EMPTY_CLASS_ARRAY : methodParameters;
  }

  public JavaMethodSignature(Method method) {
    this(method.getName(), method.getParameterTypes());
  }

  public String getMethodName() {
    return myMethodName;
  }

  @Nullable
  public final Method findMethod(Class aClass) {
    Method method = getDeclaredMethod(aClass);
    if (method == null && aClass.isInterface()) {
      method = getDeclaredMethod(Object.class);
    }
    return method;
  }

  private void collectMethods(Class aClass, List<Method> methods) {
    addMethodWithSupers(aClass, findMethod(aClass), methods);
  }

  @Nullable
  private Method getDeclaredMethod(Class aClass) {
    Method method = ReflectionUtil.getMethod(aClass, myMethodName, myMethodParameters);
    return method == null ? ReflectionUtil.getDeclaredMethod(aClass, myMethodName, myMethodParameters) : method;
  }

  private void addMethodWithSupers(Class aClass, Method method, List<Method> methods) {
    if (method != null) {
      methods.add(method);
    }
    Class superClass = aClass.getSuperclass();
    if (superClass != null) {
      collectMethods(superClass, methods);
    } else {
      if (aClass.isInterface()) {
        collectMethods(Object.class, methods);
      }
    }
    for (Class anInterface : aClass.getInterfaces()) {
      collectMethods(anInterface, methods);
    }
  }

  public final List<Method> getAllMethods(Class startFrom) {
    ArrayList<Method> methods = new ArrayList<Method>();
    collectMethods(startFrom, methods);
    return methods;
  }

  @Nullable
  public final <T extends Annotation> Method findAnnotatedMethod(Class<T> annotationClass, Class startFrom) {
    for (Method method : getAllMethods(startFrom)) {
      T annotation = method.getAnnotation(annotationClass);
      if (annotation != null && ReflectionUtil.isAssignable(method.getDeclaringClass(), startFrom)) {
        return method;
      }
    }
    return null;
  }

  public String toString() {
    return myMethodName + Arrays.asList(myMethodParameters);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;

    JavaMethodSignature that = (JavaMethodSignature)o;

    if (!myMethodName.equals(that.myMethodName)) return false;
    if (!Arrays.equals(myMethodParameters, that.myMethodParameters)) return false;

    return true;
  }

  @Override
  public int hashCode() {
    int result = myMethodName.hashCode();
    result = 31 * result + Arrays.hashCode(myMethodParameters);
    return result;
  }

}
