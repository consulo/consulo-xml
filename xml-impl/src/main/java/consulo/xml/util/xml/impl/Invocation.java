package consulo.xml.util.xml.impl;

import org.jspecify.annotations.Nullable;

/**
 * @author peter
 */
public interface Invocation {
  @Nullable
  Object invoke(DomInvocationHandler<?, ?> handler, Object[] args) throws Throwable;

}
