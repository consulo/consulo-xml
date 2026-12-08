package consulo.xml.util.xml;

import consulo.xml.dom.*;
import consulo.xml.dom.reflect.DomReflectionUtil;
import consulo.xml.dom.reflect.JavaMethod;
import consulo.xml.dom.reflect.JavaMethodSignature;
import consulo.xml.util.xml.impl.DomInvocationHandler;
import consulo.xml.util.xml.impl.DomManagerImpl;
import consulo.xml.dom.reflect.AbstractDomChildrenDescription;
import consulo.application.util.ConcurrentFactoryMap;
import consulo.proxy.advanced.AdvancedProxyBuilder;
import consulo.util.collection.FactoryMap;
import consulo.util.collection.SmartList;
import consulo.util.lang.Pair;
import consulo.util.lang.reflect.ReflectionUtil;
import consulo.xml.dom.util.proxy.InvocationHandlerOwner;

import org.jspecify.annotations.Nullable;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.*;

/**
 * @author peter
 */
public class ModelMergerImpl implements ModelMerger
{
	private final List<Pair<InvocationStrategy, Class>> myInvocationStrategies = new ArrayList<Pair<InvocationStrategy, Class>>();
	private final List<MergingStrategy> myMergingStrategies = new ArrayList<MergingStrategy>();
	private final List<Class> myMergingStrategyClasses = new ArrayList<Class>();
	private static final Class<MergedObject> MERGED_OBJECT_CLASS = MergedObject.class;

	private final Map<Method, List<Pair<InvocationStrategy, Class>>> myAcceptsCache = ConcurrentFactoryMap.createMap(method -> {
		List<Pair<InvocationStrategy, Class>> result = new ArrayList<Pair<InvocationStrategy, Class>>();
		for(int i = myInvocationStrategies.size() - 1; i >= 0; i--)
		{
			Pair<InvocationStrategy, Class> pair = myInvocationStrategies.get(i);
			if(pair.first.accepts(method))
			{
				result.add(pair);
			}
		}
		return result;
	});

	public ModelMergerImpl()
	{
		addInvocationStrategy(Object.class, new InvocationStrategy<Object>()
		{
			public boolean accepts(Method method)
			{
				return true;
			}

			public Object invokeMethod(JavaMethod javaMethod, Object proxy, Object[] args, List<Object> implementations)
					throws IllegalAccessException, InvocationTargetException
			{
				Method method = javaMethod.getMethod();
				List<Object> results = getMergedImplementations(method, args, method.getReturnType(), implementations, isIntersectionMethod(javaMethod));
				return results.isEmpty() ? null : results.get(0);
			}
		});

		addInvocationStrategy(Object.class, new InvocationStrategy<Object>()
		{
			public boolean accepts(Method method)
			{
				return Collection.class.isAssignableFrom(method.getReturnType());
			}

			public Object invokeMethod(JavaMethod method, Object proxy, Object[] args, List<Object> implementations)
					throws IllegalAccessException, InvocationTargetException
			{

				Type type = DomReflectionUtil.extractCollectionElementType(method.getGenericReturnType());
				assert type != null : "No generic return type in method " + method;
				return getMergedImplementations(method.getMethod(), args, ReflectionUtil.getRawType(type), implementations, isIntersectionMethod(method));
			}
		});


		addInvocationStrategy(Object.class, new InvocationStrategy<Object>()
		{
			public boolean accepts(Method method)
			{
				return Object.class.equals(method.getDeclaringClass());
			}

			public Object invokeMethod(JavaMethod method, Object proxy, Object[] args, List<Object> implementations)
			{
				String methodName = method.getName();
				if("toString".equals(methodName))
				{
					return "Merger: " + implementations;
				}
				if("hashCode".equals(methodName))
				{
					int result = 1;

					for(Object element : implementations)
					{
						result = 31 * result + element.hashCode();
					}

					return result;
				}
				if("equals".equals(methodName))
				{
					Object arg = args[0];
					return arg != null && arg instanceof MergedObject && implementations.equals(((MergedObject) arg).getImplementations());

				}
				return null;
			}
		});

		addInvocationStrategy(Object.class, new InvocationStrategy<Object>()
		{
			public boolean accepts(Method method)
			{
				return "isValid".equals(method.getName());
			}

			public Object invokeMethod(JavaMethod method, Object proxy, Object[] args, List<Object> implementations)
					throws IllegalAccessException, InvocationTargetException
			{
				for(Object implementation : implementations)
				{
					if(!((Boolean) method.invoke(implementation, args)))
					{
						return Boolean.FALSE;
					}
				}
				return Boolean.TRUE;
			}
		});

		addInvocationStrategy(Object.class, new InvocationStrategy<Object>()
		{
			public boolean accepts(Method method)
			{
				return void.class.equals(method.getReturnType());
			}

			public Object invokeMethod(JavaMethod method, Object proxy, Object[] args, List<Object> implementations)
					throws IllegalAccessException, InvocationTargetException
			{
				for(Object t : implementations)
				{
					method.invoke(t, args);
				}
				return null;
			}
		});

		addInvocationStrategy(Object.class, new InvocationStrategy<Object>()
		{
			public boolean accepts(Method method)
			{
				return MERGED_OBJECT_CLASS.equals(method.getDeclaringClass());
			}

			public Object invokeMethod(JavaMethod method, Object proxy, Object[] args, List<Object> implementations)
					throws IllegalAccessException, InvocationTargetException
			{
				assert "getImplementations".equals(method.getName());
				return implementations;
			}
		});

		addInvocationStrategy(DomElement.class, new InvocationStrategy<DomElement>()
		{
			public boolean accepts(Method method)
			{
				return DomInvocationHandler.ACCEPT_METHOD.equals(method);
			}

			public Object invokeMethod(JavaMethod method, DomElement proxy, Object[] args, List<DomElement> implementations)
					throws IllegalAccessException, InvocationTargetException
			{
				DomElementVisitor visitor = (DomElementVisitor) args[0];
				((DomManagerImpl) implementations.get(0).getManager()).getApplicationComponent().getVisitorDescription(visitor.getClass()).acceptElement(visitor, proxy);
				return null;
			}
		});

		addInvocationStrategy(DomElement.class, new InvocationStrategy<DomElement>()
		{
			public boolean accepts(Method method)
			{
				return DomInvocationHandler.ACCEPT_CHILDREN_METHOD.equals(method);
			}

			public Object invokeMethod(JavaMethod method, DomElement proxy, Object[] args, List<DomElement> implementations)
					throws IllegalAccessException, InvocationTargetException
			{
				DomElementVisitor visitor = (DomElementVisitor) args[0];
				for(AbstractDomChildrenDescription description : implementations.get(0).getGenericInfo().getChildrenDescriptions())
				{
					for(DomElement value : description.getValues(proxy))
					{
						value.accept(visitor);
					}
				}
				return null;
			}
		});

	}

	private boolean isIntersectionMethod(JavaMethod javaMethod)
	{
		return javaMethod.getMethod().getAnnotation(Intersect.class) != null;
	}

	public final <T> void addInvocationStrategy(Class<T> aClass, InvocationStrategy<T> strategy)
	{
		myInvocationStrategies.add(Pair.<InvocationStrategy, Class>create(strategy, aClass));
	}

	public final <T> void addMergingStrategy(Class<T> aClass, MergingStrategy<T> strategy)
	{
		myMergingStrategies.add(strategy);
		myMergingStrategyClasses.add(aClass);
	}

	public <T> T mergeModels(Class<T> aClass, T... implementations)
	{
	/*final Object o = myMergedMap.get(aClass).get(implementations);
	if (o != null) {
      return (T)o;
    }*/
		if(implementations.length == 1)
		{
			return implementations[0];
		}
		MergingInvocationHandler<T> handler = new MergingInvocationHandler<T>(aClass, Arrays.asList(implementations));
		return _mergeModels(aClass, handler, implementations);
	}

	public <T> T mergeModels(Class<T> aClass, Collection<? extends T> implementations)
	{
		return (T) mergeModels((Class) aClass, implementations.toArray());
	}


	@SafeVarargs
	@SuppressWarnings("unchecked")
	private final <T> T _mergeModels(Class<? super T> aClass, MergingInvocationHandler<T> handler, T... implementations)
	{
		Set<Class> commonClasses = getCommonClasses(new HashSet<>(), implementations);
		commonClasses.add(MERGED_OBJECT_CLASS);
		commonClasses.add(aClass);
		commonClasses.add(InvocationHandlerOwner.class);
		T t = (T) AdvancedProxyBuilder.create(Object.class).withInvocationHandler(handler).withInterfaces(commonClasses.toArray(new Class[commonClasses.size()])).build();
		//myMergedMap.get(aClass).put(implementations, t);
		return t;
	}

	private static <T extends Collection<Class>> T getCommonClasses(T result, Object... implementations)
	{
		if(implementations.length > 0)
		{
			DomUtil.getAllInterfaces(implementations[0].getClass(), result);
			for(int i = 1; i < implementations.length; i++)
			{
				ArrayList<Class> list1 = new ArrayList<Class>();
				DomUtil.getAllInterfaces(implementations[i].getClass(), list1);
				result.retainAll(list1);
			}
		}
		return result;
	}


	private static final Map<Class<? extends Object>, Method> ourPrimaryKeyMethods = new HashMap<Class<? extends Object>, Method>();

	public class MergingInvocationHandler<T> implements InvocationHandler
	{
		private final Class<? super T> myClass;
		private List<T> myImplementations;

		public MergingInvocationHandler(Class<T> aClass, List<T> implementations)
		{
			this(aClass);
			for(T implementation : implementations)
			{
				if(implementation instanceof StableElement)
				{
					throw new AssertionError("Stable values merging is prohibited: " + implementation);
				}
			}
			myImplementations = implementations;
		}

		public MergingInvocationHandler(Class<T> aClass)
		{
			myClass = aClass;
		}

		private InvocationStrategy findStrategy(Object proxy, Method method)
		{
			for(Pair<InvocationStrategy, Class> pair : myAcceptsCache.get(method))
			{
				if(Object.class.equals(pair.second) || pair.second.isInstance(proxy))
				{
					return pair.first;
				}
			}
			throw new AssertionError("impossible");
		}

		public Object invoke(Object proxy, Method method, Object[] args) throws Throwable
		{
			try
			{
				if(InvocationHandlerOwner.METHOD.equals(method))
				{
					return this;
				}

				return findStrategy(proxy, method).invokeMethod(getJavaMethod(method), proxy, args, myImplementations);
			}
			catch(InvocationTargetException e)
			{
				throw e.getCause();
			}
		}

		private JavaMethod getJavaMethod(Method method)
		{
			if(ReflectionUtil.isAssignable(MERGED_OBJECT_CLASS, method.getDeclaringClass()))
			{
				return JavaMethod.getMethod(MERGED_OBJECT_CLASS, method);
			}
			if(ReflectionUtil.isAssignable(method.getDeclaringClass(), myClass))
			{
				return JavaMethod.getMethod(myClass, method);
			}
			return JavaMethod.getMethod(method.getDeclaringClass(), method);
		}
	}

	@Nullable
	private static Object getPrimaryKey(Object implementation, boolean singleValuedInvocation)
	{
		Method method = getPrimaryKeyMethod(implementation.getClass());
		if(method != null)
		{
			Object o = DomReflectionUtil.invokeMethod(method, implementation);
			return ReflectionUtil.isAssignable(GenericValue.class, method.getReturnType()) ? ((GenericValue) o).getValue() : o;
		}
		else
		{
			if(implementation instanceof GenericValue)
			{
				return singleValuedInvocation ? Boolean.TRUE : ((GenericValue) implementation).getValue();
			}
			else
			{
				return null;
			}
		}
	}

	@Nullable
	private static Method getPrimaryKeyMethod(Class<? extends Object> aClass)
	{
		Method method = ourPrimaryKeyMethods.get(aClass);
		if(method == null)
		{
			if(ourPrimaryKeyMethods.containsKey(aClass))
			{
				return null;
			}

			for(Method method1 : aClass.getMethods())
			{
				if((method = findPrimaryKeyAnnotatedMethod(method1, aClass)) != null)
				{
					break;
				}
			}
			ourPrimaryKeyMethods.put(aClass, method);
		}
		return method;
	}

	@Nullable
	private static Method findPrimaryKeyAnnotatedMethod(Method method, Class aClass)
	{
		return method.getReturnType() != void.class && method.getParameterTypes().length == 0 ? new JavaMethodSignature(method)
				.findAnnotatedMethod(PrimaryKey.class, aClass) : null;
	}

	private List<Object> getMergedImplementations(Method method,
                                                  Object[] args,
                                                  Class returnType,
                                                  List<Object> implementations,
                                                  boolean intersect) throws IllegalAccessException, InvocationTargetException
	{

		List<Object> results = new ArrayList<Object>();

		if(returnType.isInterface())
		{
			List<Object> orderedPrimaryKeys = new SmartList<Object>();
			Map<Object, List<Set<Object>>> map = FactoryMap.create(key ->
			{
				orderedPrimaryKeys.add(key);
				return new SmartList<Set<Object>>();
			});
			Map<Object, int[]> counts = FactoryMap.create(k -> new int[implementations.size()]);
			for(int i = 0; i < implementations.size(); i++)
			{
				Object t = implementations.get(i);
				Object o = method.invoke(t, args);
				if(o instanceof Collection)
				{
					for(Object o1 : (Collection) o)
					{
						addToMaps(o1, counts, map, i, results, false, intersect);
					}
				}
				else if(o != null)
				{
					addToMaps(o, counts, map, i, results, true, intersect);
				}

			}

			for(Object primaryKey : orderedPrimaryKeys)
			{
				for(Set<Object> objects : map.get(primaryKey))
				{
					results.add(mergeImplementations(returnType, new ArrayList<Object>(objects)));
				}
			}
		}
		else
		{
			HashSet<Object> map = new HashSet<Object>();
			for(Object t : implementations)
			{
				Object o = method.invoke(t, args);
				if(o instanceof Collection)
				{
					map.addAll((Collection<Object>) o);
				}
				else if(o != null)
				{
					map.add(o);
					break;
				}
			}
			results.addAll(map);
		}
		return results;
	}

	protected final Object mergeImplementations(Class returnType, List<Object> implementations)
	{
		for(int i = myMergingStrategies.size() - 1; i >= 0; i--)
		{
			if(ReflectionUtil.isAssignable(myMergingStrategyClasses.get(i), returnType))
			{
				Object o = myMergingStrategies.get(i).mergeChildren(returnType, implementations);
				if(o != null)
				{
					return o;
				}
			}
		}
		if(implementations.size() == 1)
		{
			return implementations.get(0);
		}
		return mergeModels(returnType, implementations);
	}

	private boolean addToMaps(Object o,
                              Map<Object, int[]> counts,
                              Map<Object, List<Set<Object>>> map,
                              int index,
                              List<Object> results,
                              boolean singleValuedInvocation,
                              boolean intersect) throws IllegalAccessException, InvocationTargetException
	{
		Object primaryKey = getPrimaryKey(o, singleValuedInvocation);
		if(primaryKey != null || singleValuedInvocation)
		{
			List<Set<Object>> list = map.get(primaryKey);
			int[] indices = counts.get(primaryKey);
			int objIndex = intersect ? indices[index] : indices[index]++;
			if(list.size() <= objIndex)
			{
				list.add(new LinkedHashSet<Object>());
			}
			list.get(objIndex).add(o);
			return false;
		}

		results.add(o);
		return true;
	}


}
