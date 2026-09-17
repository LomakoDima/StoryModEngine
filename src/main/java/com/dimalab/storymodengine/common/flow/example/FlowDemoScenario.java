package com.dimalab.storymodengine.common.flow.example;

import com.dimalab.storymodengine.common.flow.Flow;
import com.dimalab.storymodengine.common.flow.FlowDefinition;
import com.dimalab.storymodengine.common.flow.Scope;
import com.dimalab.storymodengine.common.flow.Transition;
import com.dimalab.storymodengine.api.flow.annotation.AutoFlow;
import com.dimalab.storymodengine.common.logging.EngineLog;
import net.minecraft.resources.ResourceLocation;

public final class FlowDemoScenario {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("storymodengine", "flow_demo");

    @AutoFlow
    public static final FlowDefinition DEMO = new FlowDefinition(ID, Flow.sequence(
            Flow.action(ctx -> EngineLog.channel("Flow").success("Flow started").toChat(ctx.player())),
            Flow.choice(
                    new Transition("optionA", path("A")),
                    new Transition("optionB", path("B"))),
            Flow.action(ctx -> EngineLog.channel("Flow").info(
                    "Path taken: {}", ctx.<String>getVariable(Scope.INSTANCE, "path")).toChat(ctx.player())),
            Flow.subFlow(Flow.sequence(
                    Flow.action(ctx -> ctx.log("SubFlow: inner step running")),
                    Flow.action(ctx -> ctx.setVariable(Scope.INSTANCE, "subFlowRan", true)))),
            Flow.action(ctx -> EngineLog.channel("Flow").success("SubFlow completed").toChat(ctx.player())),
            Flow.action(ctx -> EngineLog.channel("Flow").info("Waiting for event...").toChat(ctx.player())),
            Flow.waitForEvent(FlowDemoSignalEvent.class,
                    (ctx, event) -> event.player() != null && event.player().equals(ctx.player())),
            Flow.action(ctx -> EngineLog.channel("Flow").success("Event received").toChat(ctx.player()))
    ));

    private FlowDemoScenario() {
    }

    private static Flow path(String label) {
        return Flow.sequence(
                Flow.action(ctx -> {
                    ctx.setVariable(Scope.INSTANCE, "path", label);
                    EngineLog.channel("Flow").success("Choice selected: {}", label).toChat(ctx.player());
                }),
                Flow.wait(60));
    }
}
