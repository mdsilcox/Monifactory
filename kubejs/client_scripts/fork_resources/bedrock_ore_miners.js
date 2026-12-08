/**
 * GregTech's own bedrock ore miners are switched on by doBedrockOres (which the void miner needs for the
 * prospector's bedrock ore mode) but aren't part of the fork's design, and nothing crafts them. Hide them.
 */
JEIEvents.hideItems(event => {
    event.hide(["gtceu:mv_bedrock_ore_miner", "gtceu:hv_bedrock_ore_miner", "gtceu:ev_bedrock_ore_miner"]);
});
