/**
 * With doForkResources off the void miner has no recipes and no deposits, so take its pieces out of EMI.
 */
JEIEvents.hideItems(event => {
    if (!doForkResources) event.hide(/^(kubejs|gtceu):void_(miner|drill)/);
});
