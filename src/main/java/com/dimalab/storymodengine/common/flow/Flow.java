package com.dimalab.storymodengine.common.flow;

import com.dimalab.storymodengine.api.flow.Evaluator;
import com.dimalab.storymodengine.api.event.Event;
import com.dimalab.storymodengine.common.concurrent.AsyncTask;
import com.dimalab.storymodengine.common.flow.node.Action;
import com.dimalab.storymodengine.common.flow.node.AsyncNode;
import com.dimalab.storymodengine.common.flow.node.Branch;
import com.dimalab.storymodengine.common.flow.node.Checkpoint;
import com.dimalab.storymodengine.common.flow.node.Choice;
import com.dimalab.storymodengine.common.flow.node.Condition;
import com.dimalab.storymodengine.common.flow.node.EventWaiter;
import com.dimalab.storymodengine.common.flow.node.Loop;
import com.dimalab.storymodengine.common.flow.node.Node;
import com.dimalab.storymodengine.common.flow.node.Parallel;
import com.dimalab.storymodengine.common.flow.node.PolicyNode;
import com.dimalab.storymodengine.common.flow.node.Selector;
import com.dimalab.storymodengine.common.flow.node.Sequence;
import com.dimalab.storymodengine.common.flow.node.SubFlow;
import com.dimalab.storymodengine.common.flow.node.TaskAction;
import com.dimalab.storymodengine.common.flow.node.Wait;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public final class Flow {

    private final Supplier<Node> factory;

    private Flow(Supplier<Node> factory) {
        this.factory = factory;
    }

    public Node instantiate() {
        return factory.get();
    }

    public static Flow labeled(String label, Flow inner) {
        return new Flow(() -> inner.instantiate().withLabel(label));
    }

    public static Flow action(Consumer<FlowContext> action) {
        return new Flow(() -> new Action(action));
    }

    public static Flow actionResult(Function<FlowContext, Boolean> action) {
        return new Flow(() -> new Action(action));
    }

    public static Flow condition(Evaluator<Boolean> evaluator) {
        return new Flow(() -> new Condition(evaluator));
    }

    public static Flow sequence(Flow... children) {
        List<Flow> copy = List.of(children);
        return new Flow(() -> new Sequence(copy));
    }

    public static Flow parallel(Flow... children) {
        List<Flow> copy = List.of(children);
        return new Flow(() -> new Parallel(copy));
    }

    public static Flow selector(Flow... children) {
        List<Flow> copy = List.of(children);
        return new Flow(() -> new Selector(copy));
    }

    public static Flow branch(Evaluator<Boolean> condition, Flow whenTrue, Flow whenFalse) {
        return new Flow(() -> new Branch(condition, whenTrue, whenFalse));
    }

    public static Flow choice(Transition... options) {
        List<Transition> copy = List.of(options);
        return new Flow(() -> new Choice(copy));
    }

    public static Flow wait(int ticks) {
        return new Flow(() -> new Wait(ticks));
    }

    public static <E extends Event> Flow waitForEvent(Class<E> eventType, BiPredicate<FlowContext, E> filter) {
        return waitForEvent(eventType, filter, Timeout.NONE);
    }

    public static <E extends Event> Flow waitForEvent(Class<E> eventType, BiPredicate<FlowContext, E> filter, Timeout timeout) {
        return new Flow(() -> new EventWaiter<>(eventType, filter, timeout));
    }

    public static <T> Flow async(Function<FlowContext, AsyncTask<T>> starter) {
        return new Flow(() -> new AsyncNode<>(starter, null));
    }

    public static <T> Flow await(Function<FlowContext, AsyncTask<T>> starter, BiConsumer<FlowContext, T> consumer) {
        return new Flow(() -> new AsyncNode<>(starter, consumer));
    }

    public static Flow subFlow(Flow inner) {
        return new Flow(() -> new SubFlow(inner));
    }

    public static Flow task(Supplier<Task> factory) {
        return new Flow(() -> new TaskAction(factory));
    }

    public static Flow loop(Evaluator<Boolean> condition, Flow body) {
        return new Flow(() -> new Loop(condition, null, body));
    }

    public static Flow repeat(Evaluator<Long> times, Flow body) {
        return new Flow(() -> new Loop(null, times, body));
    }

    public static Flow waitUntil(Evaluator<Boolean> condition) {
        return task(() -> context -> Boolean.TRUE.equals(condition.evaluate(context)) ? Result.SUCCESS : Result.RUNNING);
    }

    public static Flow checkpoint() {
        return new Flow(Checkpoint::new);
    }

    public static Flow withPolicy(FailurePolicy policy, Flow child) {
        return new Flow(() -> new PolicyNode(policy, child, null, 1));
    }

    public static Flow lazy(Supplier<Flow> supplier) {
        return new Flow(() -> supplier.get().instantiate());
    }

    public static Flow retry(int maxAttempts, Flow child) {
        return new Flow(() -> new PolicyNode(FailurePolicy.RETRY, child, null, maxAttempts));
    }

    public static Flow fallback(Flow primary, Flow alternative) {
        return new Flow(() -> new PolicyNode(FailurePolicy.FALLBACK, primary, alternative, 1));
    }
}
