package consulo.xml.util.xml.impl;

/**
 * @author peter
 */
public class GetCollectionChildInvocation implements Invocation {
  private final CollectionChildDescriptionImpl myDescription;

  public GetCollectionChildInvocation(CollectionChildDescriptionImpl qname) {
    myDescription = qname;
  }

  public Object invoke(DomInvocationHandler<?, ?> handler, Object[] args) throws Throwable {
    return handler.getCollectionChildren(myDescription, myDescription.getTagsGetter());
  }

}
