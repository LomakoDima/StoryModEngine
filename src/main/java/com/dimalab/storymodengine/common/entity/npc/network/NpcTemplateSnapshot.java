package com.dimalab.storymodengine.common.entity.npc.network;

/**
 * The part of an {@code npc "<name>" { }} template the client needs to show that NPC — its appearance only. Behaviour,
 * position, attributes and interaction flows stay on the server. {@code skin} is empty when the template names none.
 */
public record NpcTemplateSnapshot(String name, String model, String skin, String displayName) {
}
