# HW4-C Context: Actor-Critic in TextWorld (PyTorch)

Orientation notes for starting HW4-C. Written 2026-12-13 after finishing HW4-B (local score 48/48).
Facts marked **(verified)** were checked by running the environment in the `CS-3600` conda env.

> **Academic integrity:** the HW4-C notebook (Grading cell) says *"all code must be written by yourself,
> and no one else (classmates, excessive internet resources, LLMs, etc.)."* Use this file for orientation
> and concepts. Write the implementation yourself, and check Ed or course staff about what kind of help is allowed.

---
## 1. What changed from HW4-B

| | HW4-B (tabular Q-learning) | HW4-C (actor-critic) |
|---|---|---|
| What is learned | `q_table[state_hash][action_str]` | a neural network: **actor** (policy logits) + **critic** (V(s)) |
| State | `make_state(infos)` hash string | `featurize_state(infos)`, a fixed-length `torch.Tensor` **you design** |
| Actions | whatever `validActions` lists | fixed list `ACTIONS` (6 entries) + a **mask** for what's valid now |
| Exploration | epsilon-greedy | built in: **sample** from the softmax policy while training |
| Evaluation | greedy over Q | greedy `argmax` over **masked** logits |
| Hyperparameters | constant `set_parameters()` | `set_parameters(num_rooms, num_lava_rooms)`, which **can scale with map size** |
| Graded game | `lava`, 8 seeds, 5/8 needed | `lava`, seeds **0, 1, 2**, **2/3** needed |

`make_state` is **no longer imported** (cell 5). `hash_state`, `obs_location`, `parse_inventory` and the other helpers are still available.
`helpers.py` and `textworld-express.jar` are byte-identical to HW4-B's **(verified)**.

## 2. Files

| Path | What it is |
|---|---|
| `HW4-C/HW4-C-release.ipynb` | The notebook. Submit it as `submission.ipynb`. |
| `HW4-C/helpers.py` | Same parsing helpers as HW4-B. |
| `HW4-C/textworld-express.jar` | Simulator with the `lava` game (same jar as HW4-B). |
| `HW4-C/HW4C_Release.zip` | Original release archive. |

Environment: conda env **CS-3600**, Python 3.10, torch 2.14 (CPU is fine), Java 21 **(verified)**.
The install cell clones `TextWorldExpress-CS3600` again. If it's already installed from HW4-B you can skip that cell.

## 3. What you implement (5 places, all in `# export` cells)

| Cell | Item | Notes |
|---|---|---|
| 16 | `get_action_mask(valid_actions)` | Returns a **bool** tensor of shape `(len(ACTIONS),)`, True where `ACTIONS[i]` is in `valid_actions`. |
| 21 | `featurize_state(infos)` | Returns a 1-D tensor of shape `(STATE_DIM,)`. `STATE_DIM = MAX_ROOMS + 3 = 27` is **fixed** (cell 20, do not modify). |
| 26 | `ActorCriticNetwork.__init__` / `forward` | At least one hidden layer, then an **actor head** (`action_dim` logits) and a **critic head** (1 scalar). `forward` returns `(actor_out, critic_out)`. |
| 29 | `train_actor_critic(...)` | One-step (online) actor-critic, with a gradient step after **every** transition. `torch.manual_seed`, the network, and Adam are already created. Keep them. |
| 31 | `set_parameters(num_rooms, num_lava_rooms)` | The values the autograder uses. They may depend on map size. |
| 36 | `run_policy(network, env, seed, max_policy_length)` | Greedy rollout. Returns `(actions, total_reward)`. |

Provided constants: `ACTIONS = ["move north", "move south", "move east", "move west", "take coin", "put coin in box"]`.

## 4. Environment API (same as HW4-B)

```text
obs, infos = env.reset(seed=seed, gameFold="train")       # 2 values; same map every episode
obs, reward, done, infos = env.step(action_str)           # 4 values
```
- `infos` keys **(verified)**: `done, inventory, look, numMoves, observation, reward, score, scoreRaw,
  taskDescription, taskfailure, tasksuccess, validActions`.
- `reward` is the score delta. Lava death gives a **negative** reward and ends the episode. Coin-in-box ends it with total reward 1.0.
- `validActions` also contains things outside `ACTIONS` (`"look around"`, `"inventory"`, and in mapreader
  `"read map"`, `"put map in box"`, `"task"`). The mask ignores them automatically, because only `ACTIONS` gets a slot.
- Lava start room example (8 rooms, seed 3) **(verified)**: `"You are in the room 1. In one part of the room you see a box, that is empty. To the South you see the room 6. To the East you see the room 2."`, and validActions `['inventory', 'look around', 'move east', 'move south']`.
- Gold path for that map: `move south, move west, move south, take coin, move north, move east, move north, put coin in box`.

## 5. Designing `featurize_state` (the real design decision)

You have exactly **27 numbers**: `MAX_ROOMS = 24` slots plus **3** extras.
The notebook suggests a one-hot room id in the first 24 slots and 3 flags in the rest, for example:
- coin in inventory (from `parse_inventory(...)`, or by checking `infos["inventory"]`),
- coin visible in this room,
- box visible in this room.

(Walkable directions are already implied by the room id, since the map is fixed per seed, and the mask handles validity.)

**⚠ Room-id collision issue (verified):** lava rooms are named `"room 1"` … `"room N"` (`obs_location(infos["look"])` → `'room 12'`).
The notebook's example `int(hash_state(room_name), 16) % MAX_ROOMS` maps these names to the same slot:

| Slot | Rooms that collide |
|---|---|
| 0 | **room 1 (start / box)**, room 7, room 19 |
| 6 | room 3, room 4 |
| 9 | room 5, room 15 |
| 4 | room 6, room 8 |
| 23 | room 9, room 16, room 23 |
| 2 | room 14, room 20, room 21 |

So with that hash, every graded map of 7+ rooms has at least one pair of rooms the network **cannot tell apart**
(1 collision at 5–6 rooms, 2 at 7, 3 at 8–12). If one of the pair borders lava and the other doesn't, the policy gets confused.
Consider a representation where every room up to 24 gets its own slot, and keep it deterministic: **never Python's `hash()`**.
Whatever you choose must work for any map size, not specific seeds (no hard-coding).
`mapreader` (ungraded) uses real names like `"side yard"` and `"attic"`, so make sure your featurizer at least doesn't crash there.

## 6. Actor-critic concepts and PyTorch pieces

Per transition `(s, a, r, s', done)`:
```text
target    = r + gamma * V(s') * (1 - done)        # computed under torch.no_grad()
advantage = target - V(s)                         # detached: it is a constant weight for the actor
actor_loss  = -log π(a|s) * advantage
critic_loss = MSE(V(s), target)                   # V(s) here MUST keep its gradient
loss = actor_loss + critic_loss  ->  zero_grad, backward, step
```
PyTorch building blocks you'll need (all already imported in cell 5): `nn.Linear`, an activation
(`torch.relu` / `nn.ReLU`), `Tensor.masked_fill(~mask, float("-inf"))`, `Categorical(logits=...)`
with `.sample()` and `.log_prob(action)`, `nn.functional.mse_loss` (or `(v - t) ** 2`),
`optimizer.zero_grad()`, `loss.backward()`, `optimizer.step()`, `torch.no_grad()`, `.detach()`, `.item()`, `.argmax()`.

Things to get straight:
- **Two forward passes per step:** one on `s` **with** gradient (for log-prob and V(s)), and one on `s'` **without** gradient (for the target).
- **Terminal handling:** `(1 - done)` zeroes the bootstrap. Lava death and success both end the episode (the same classic bug as HW4-B).
- **Masking:** set invalid logits to `-inf` *before* building the distribution, so invalid actions get exactly 0 probability.
  If a mask were ever all False, the softmax would give NaN, so think about whether that can happen in a state where you still act.
- **Shapes:** a single state is `(27,)`. `nn.Linear` accepts that directly, but keep the critic output consistent
  (e.g. `.squeeze()` it) so `mse_loss` isn't comparing `(1,)` with `()`.
- **Training samples, evaluation is greedy:** `train_actor_critic` samples from `Categorical`. `run_policy` uses `argmax` over masked logits inside `torch.no_grad()`.
- `action` index ↔ string: `ACTIONS[idx]` for `env.step`, and `.item()` to turn a tensor index into an int.

## 7. Grading (60 pts, all on `lava`, `moveErrorProb=25,lateralBias=2`, doors off)

- **Visible (45):** `(numRooms, numLavaRooms)` = 5/1, 6/1, 7/1, 8/2, 10/2, at 9 pts each. Seeds **0, 1, 2**.
- **Hidden (15):** "a size in between the visible ones," run once with **1** lava room and once with **2** (7.5 pts each).
  Likely 9 rooms, so test `9/1` and `9/2`, and also `11/2` to be safe.
- A run passes if total reward ≥ 1.0. A size gets full credit at **2 of 3** passing runs, proportional below that.
- **Time limit:** a per-run timeout shown in the autograder output (the value isn't in the notebook). Neural training is much
  slower than filling a Q-table, so time each run locally. Cell 51 calls `torch.set_num_threads(1)`, same as the autograder.
- Cell 51 prints exactly the visible Gradescope score. Use it as the benchmark (it takes several minutes).
- `run_environment` (cell 49) seeds `random`, `np.random` and `torch` per run. Determinism comes from `torch.manual_seed(seed)`
  plus the fixed env seed, so don't add unseeded randomness.
- Visual inspection: no hard-coded actions or values for specific tests, no altered provided cells, no prints in your code,
  and helpers **nested** inside the function that uses them.

## 8. Lessons carried over from HW4-A / HW4-B

1. **Don't rename provided variables.** In HW4-B, `total_reward` got renamed to `running_reward` on provided lines outside the
   `### YOUR CODE` region. It worked, but it counts as altering a provided cell. Keep `actions` / `total_reward` exactly as given.
2. **Watch for degenerate early behavior.** In HW4-B, deterministic tie-breaking on an all-zero table sent the agent to the
   alphabetically first action ("close door to south" 6,516 times) and training never saw a reward. The HW4-C equivalent: if the
   policy collapses early (for example, the learning rate is too high), it stops exploring. Check that training episodes actually reach the coin.
3. **Export isolation:** only `# export` cells reach the autograder. Everything your code uses must come from cells 5/6/19 imports,
   the provided constants, or be nested inside your function.
4. **Check numeric types, shapes and edge cases** (4-A: `np.pad` with `-inf` on int arrays). Here: bool vs. float masks, `(1,)` vs. `()`
   critic outputs, `float("-inf")` in logits, and states never seen during training.
5. **Variable naming:** reusing a name (like `action` inside a generator in HW4-B) can be harmless and still confusing. Keep the
   tensor index (`action_idx`) separate from the string (`ACTIONS[action_idx]`).
6. **Test beyond the given cells:** time each config, try the probable hidden sizes (9/1, 9/2), then restart the kernel and run all.

## 9. Suggested order of work

1. Run the imports, then the mapreader cell (12) and the lava cell (41). Confirm Java and torch work.
2. `get_action_mask`: test it on `infos["validActions"]` from a reset.
3. `featurize_state`: run cell 23 (shape assert). Print features for a few rooms and check that different rooms give different vectors.
4. `ActorCriticNetwork`: build one and call it on a featurized state. Check the output shapes are `(6,)` and a scalar or `(1,)`.
5. `train_actor_critic`: start on mapreader (cell 33), then lava (cell 43). Track the episode returns in a scratch cell (not the export cell).
6. `run_policy`: cells 38 / 45.
7. Tune `set_parameters(num_rooms, num_lava_rooms)` against cell 51 while timing it. Then try 9/1 and 9/2, restart, run all, and submit as `submission.ipynb`.
