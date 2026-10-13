# War phase 6: the city's side (13 Oct 2026)

## The result
- The city can fight back now. It is already in your game (installed 08:00 on 13 Oct, while Minecraft was closed).
- Two kinds of city defender:
  - Swordsman: chain mail, a blue and white tabard with a gold cross, a round steel helmet with a nose guard, an iron sword.
  - Knight: full plate, a great helm with a red and white plume, a blue and white kite shield on his arm, a diamond sword. He is twice as tough and hits harder.
- Iron golems are much stronger: 500 health (was 100), they hit harder, have armour, walk faster and see enemies from 64 blocks.
- A cannon and a catapult, both real 3D models:
  - The cannon has a black cast barrel on a wooden carriage with spoked iron wheels. It aims, lights its fuse, fires with black smoke and flame, and rolls back. It also fires at jets flying over the city.
  - The catapult has a wooden frame on four wheels, a twisted rope spring and a winch. It throws a burning boulder high in the air that digs a crater where it lands, then winds its arm back for the next throw.
- In peace nobody attacks you or your army. In war the city fights the army only. Proven in the test game:
  - A swordsman kills a player with no armour in 2 hits, a knight in 2 hits. In peace they leave you alone.
  - A swordsman against your tank does very little (27 damage in 10 seconds, of 600).
  - The cannon fired at a tank 80 blocks away: 5 shots, all 5 landed within 1 block of it.
  - The catapult threw at a tank 100 blocks away: 3 boulders, all within 4 blocks, each digging a crater 6 deep.
  - A golem ignores soldiers in peace, and goes after them as soon as the war starts.
  - The cannon hit a circling jet 2 times in 6 shots, never more than 1 in 3.
- They are light for the computer: a battle of 12 defenders, 2 golems, a cannon and a catapult costs a few hundredths of a thousandth of a second each per game tick.
- Fixed old things:
  - The small tank no longer gets stuck in its own crater. It drove out every time in 3 full test runs.
  - Holding F in the jet or the tank now fires exactly on time even when the game stutters.
- The look: 15 pictures in `war/screens/phase6-*.png`, every one checked: the swordsman, the knight with his shield, the golem, the cannon (front and back), the cannon firing, the catapult cocked, the catapult mid-throw, a boulder in flight, the four side by side, and a line of 12 defenders.
- Full test: 145 passed, 0 failed.

## What Ethan should do
- Nothing to install: just open Minecraft.
- To try them:
  - `/warspawn defender swordsman 4` (or `knight`) puts defenders in a row in front of you.
  - `/warspawn cannon`, `/warspawn catapult`, `/warspawn golem 2`.
- They only fight once a war is on. The war buttons and the city come in later phases. The cannon and catapult in the creative tab are for your army; the ones `/warspawn` makes are the city's.

## What is not working or not proven
- Nothing you can see failed in the tests.
- Not checked by a person in the real game: how a real fight feels.
- The old grey bar in the soldier pictures was test scenery (the jet test's runway in the sky), not the mod; it is gone. A thinner grey strip still shows in that one test picture. It is not a block or a creature; it looks like a cloud, not proven.
- The pictures were re-shot after the last full test with a better camera timing. Only the test's camera changed, not the game.
