package com.dimalab.storymodengine.common.dialogue.example;

import com.dimalab.storymodengine.common.StoryModEngine;
import com.dimalab.storymodengine.common.dialogue.DialogueDefinition;
import com.dimalab.storymodengine.common.dialogue.DialogueLine;
import com.dimalab.storymodengine.api.dialogue.DialogueMode;
import com.dimalab.storymodengine.common.dialogue.DialogueSpeaker;
import com.dimalab.storymodengine.common.dialogue.DialogueSpeakerRegistry;
import com.dimalab.storymodengine.common.dialogue.DialogueWindowAnimation;
import com.dimalab.storymodengine.api.dialogue.annotation.AutoDialogue;
import net.minecraft.resources.ResourceLocation;

public final class DialogueExamples {

    private static final String PLACEHOLDER_AVATAR = "minecraft:textures/item/diamond.png";

    static {
        DialogueSpeakerRegistry.register(new DialogueSpeaker("npc", "The Stranger", 0xFF66CCFF));
        DialogueSpeakerRegistry.register(new DialogueSpeaker("merchant", "Old Merchant", 0xFFDDAA33));
        DialogueSpeakerRegistry.register(new DialogueSpeaker("sphinx", "The Sphinx", 0xFFAA66FF));
    }

    @AutoDialogue
    public static final DialogueDefinition VILLAGE_GUARD = DialogueDefinition.builder(id("village_guard"))
            .title("Village Guard")
            .node("start")
                .line("Guard", "Halt! Who are you?")
                .choice("I'm a traveller.").gotoNode("traveller")
                .choice("None of your business.").gotoNode("rude")
            .node("traveller")
                .line("Guard", "Then welcome to the village. Mind the wolves after dark.")
                .end()
            .node("rude")
                .line("Guard", "Then move along, stranger.")
                .end()
            .build();

    @AutoDialogue
    public static final DialogueDefinition ENCOUNTER = DialogueDefinition.builder(id("encounter"))
            .title("The Encounter")
            .node("start")
                .line("npc", "Ты всё-таки пришёл.")
                .line(DialogueLine.builder("npc", "Смотри — вот мой знак.")
                        .portrait(PLACEHOLDER_AVATAR)
                        .nameColor(0xFFFF5555)
                        .build())
                .line("npc", "Я ждал тебя дольше, чем ты думаешь — с той самой ночи, когда всё это "
                        + "началось, я не переставал следить за дорогой, надеясь, что рано или поздно ты всё же появишься здесь.")
                .line(DialogueLine.builder("Player", "Я не мог оставить это так.").mode(DialogueMode.THOUGHT).build())
                .line(DialogueLine.builder("npc", "Тише... нас могут услышать.").mode(DialogueMode.WHISPER).build())
                .line(DialogueLine.builder("npc", "ТЫ ХОТЬ ПОНИМАЕШЬ, ЧТО НАДЕЛАЛ?!").mode(DialogueMode.SHOUT).build())
                .line(DialogueLine.builder("npc", "...Прости. Не сдержался.").mode(DialogueMode.MUTTER).build())
                .line(DialogueLine.builder("npc", "Тогда ответь мне...").animation(DialogueWindowAnimation.SLIDE).build())
                .choice("Помочь ему").gotoNode("help")
                .choice("Отказаться").gotoNode("leave")
                .choice("Спросить подробнее").gotoNode("ask")
            .node("help")
                .line("npc", "Хорошо. Тогда идём.")
                .end()
            .node("leave")
                .line("npc", "Понятно...")
                .end()
            .node("ask")
                .line("npc", "Что именно произошло?")
                .end()
            .build();

    @AutoDialogue
    public static final DialogueDefinition MERCHANT = DialogueDefinition.builder(id("merchant"))
            .title("The Merchant")
            .node("start")
                .line("merchant", "Товар хороший, но задёшево не отдам.")
                .choice("Сколько ты хочешь?").gotoNode("price")
                .choice("Слишком дорого, я пошёл.").gotoNode("leave")
            .node("price")
                .line("merchant", "Пятьдесят монет — и ни медяком меньше.")
                .choice("По рукам.").gotoNode("deal")
                .choice("Может, скинешь цену?").gotoNode("haggle")
                .choice("Нет, это слишком много.").gotoNode("leave")
            .node("haggle")
                .line("merchant", "Хмм... ладно, тридцать пять — и только потому что ты мне понравился.")
                .choice("Согласен.").gotoNode("deal")
                .choice("Всё равно дорого.").gotoNode("leave")
            .node("deal")
                .line("merchant", "Прекрасный выбор! Забирай, не пожалеешь.")
                .end()
            .node("leave")
                .line("merchant", "Как знаешь. Другой покупатель найдётся.")
                .end()
            .build();

    @AutoDialogue
    public static final DialogueDefinition RIDDLE = DialogueDefinition.builder(id("riddle"))
            .title("The Sphinx's Riddle")
            .node("start")
                .line("sphinx", "Ответь мне, путник: кто ходит на четырёх ногах утром, на двух — днём, и на трёх — вечером?")
                .choice("Человек").gotoNode("correct")
                .choice("Паук").gotoNode("wrong")
                .choice("Не знаю").gotoNode("dontknow")
            .node("correct")
                .line("sphinx", "Верно. Проходи, путник.")
                .end()
            .node("wrong")
                .line(DialogueLine.builder("sphinx", "НЕВЕРНО!").mode(DialogueMode.SHOUT).build())
                .line("sphinx", "Ты не пройдёшь.")
                .end()
            .node("dontknow")
                .line(DialogueLine.builder("sphinx", "Тогда подумай ещё раз...").mode(DialogueMode.WHISPER).build())
                .choice("Человек").gotoNode("correct")
                .choice("Сдаюсь").gotoNode("wrong")
            .build();

    private DialogueExamples() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(StoryModEngine.MODID, path);
    }
}
