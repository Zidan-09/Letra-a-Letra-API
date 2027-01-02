import { runFlow } from "../flows/match-preparation.flow.js";

export async function run() {
    console.log("\n--------Init Match Preparation Tests--------\n");

    await runFlow();
}
