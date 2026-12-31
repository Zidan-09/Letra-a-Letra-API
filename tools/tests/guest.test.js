import { runFlow } from "../flows/guest.flow.js";

export async function run() {
    console.log("\n--------Init Guest Tests--------\n");

    await runFlow();
}
