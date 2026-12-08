package consulo.xml.util.xml.impl;

import consulo.util.lang.Pair;

/**
 * @author peter
 */
public class GetFixedChildInvocation implements Invocation {
  private final Pair<FixedChildDescriptionImpl,Integer> myPair;

  public GetFixedChildInvocation(Pair<FixedChildDescriptionImpl, Integer> pair) {
    myPair = pair;
  }

  public Object invoke(DomInvocationHandler<?, ?> handler, Object[] args) throws Throwable {
    return handler.getFixedChild(myPair).getProxy();
  }
}
