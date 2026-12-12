// taruh di <mods>/scripts/hello.js
var n = 0;
function onGameStart() { Nocta.toast("Nocta: script jalan"); }
function modTick() { n++; if (n % 200 == 0) Nocta.log("tick " + n); }
function onGameStop() { Nocta.log("game stop"); }
