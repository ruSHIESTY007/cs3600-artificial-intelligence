package textworldexpress.games

import textworldexpress.JSON
import textworldexpress.objects.{Box, Coin, FastObject, Room}
import textworldexpress.struct.{ActionHistory, GameScore, Scorer, StepResult, TextGame}

import scala.collection.mutable
import scala.collection.mutable.{ArrayBuffer, ListBuffer}
import scala.util.Random
import scala.util.control.Breaks.{break, breakable}


// A visible, in-room hazard marker for lava rooms -- shows up naturally in the room's generated
// description (e.g. "You are in the closet. In one part of the room you see an ocean of
// bubbling, searing lava ..."). Lava rooms keep ordinary room names (e.g. "room 4") -- this is
// what actually communicates the danger to the player, not the room's name.
class LavaHazard() extends FastObject("molten lava") {
  override def getDescription():String = {
    "an ocean of bubbling, searing lava -- entering this room is instantly fatal"
  }

  override protected def mkClone():FastObject = new LavaHazard()
}


// 'taskObjects' contains the reference to the coin. Mirrors MapReaderGameScoring (1 pt for
// inventory, 2 pts for box, success at maxScore), plus: stepping into a lava room is an instant,
// unambiguous failure that overrides any partial credit already earned.
class LavaGameScoring(val taskObjects:ArrayBuffer[FastObject], box:Box, lavaRoomNames:Set[String], getCurrentLocationName: () => String) extends Scorer {

  def doScoring(): Unit = {
    var curScore:Double = 0
    var taskFailure:Boolean = false
    var taskSuccess:Boolean = false

    for (taskObject <- taskObjects) {
      if ((taskObject.currentContainer != null) && (taskObject.currentContainer.name == "inventory")) {
        curScore += 1
      }
    }
    for (taskObject <- taskObjects) {
      if ((taskObject.currentContainer != null) && (taskObject.currentContainer.name == box.name)) {
        curScore += 2
      }
    }

    if (lavaRoomNames.contains(getCurrentLocationName())) {
      taskFailure = true
      curScore = -1 * this.calculateMaxScore()
    } else if (curScore == this.calculateMaxScore()) {
      taskSuccess = true
    }

    val normalizedScore = curScore / maxScore
    val scores = new GameScore(scoreRaw = curScore, scoreNormalized = normalizedScore, taskSuccess = taskSuccess, taskFailure = taskFailure)
    this.curScore = scores
  }

  def calculateMaxScore():Double = {
    this.taskObjects.length * 2
  }

}


class LavaGame(val locations:Array[Room], val taskObjects:ArrayBuffer[FastObject], val box:Box, val lavaRoomNames:Set[String], val startLocation:Room, val moveErrorProb:Int, val lateralBias:Int, val limitInventorySize:Boolean, val seed:Long = 0, val generationProperties:Map[String, Int]) extends TextGame {

  // Inventory
  var agentInventory = new FastObject("inventory")

  // Initial location
  var agentLocation:Room = startLocation

  // Objects that have been deleted from the environment, but whose status should still be tracked
  val deletedObjects = new ArrayBuffer[FastObject]()

  // Scorer
  val scorer:Scorer = new LavaGameScoring(taskObjects, box, lavaRoomNames, () => this.agentLocation.name)

  // A list of the most recently generated valid actions (for step() )
  var lastValidActions = ListBuffer.empty[(String, Int, Array[FastObject])]

  // The action/observation history
  var history = new ArrayBuffer[ActionHistory]

  // Maximum capacity of the inventory (if limitInventorySize is enabled)
  val inventoryMaxCapacity = this.taskObjects.length + 1

  // Internal game random number generator -- used for shuffling the valid-action list (as in
  // other games) and for the accidental-move redirection below, so results are reproducible from `seed`.
  val random = new Random(seed)

  val taskDesc = "Your task is to find the coin and bring it back to the box in the " + startLocation.name + ". Some rooms are filled with lava -- entering one is instantly fatal and ends the game. Move carefully!"

  /*
   * Cloning
   */
  def deepCopy():LavaGame = {
    val existingSpecialObjects = taskObjects ++ ArrayBuffer[FastObject](box)
    val foundSpecialClones = new ArrayBuffer[FastObject]

    // Step 1: Clone locations
    val locationsClone = new Array[Room](locations.length)
    for (i <- 0 until locations.length) {
      locationsClone(i) = locations(i).deepCopy(existingTaskObjects = existingSpecialObjects, copyTaskObjects = foundSpecialClones)
    }

    // Step 2: Connect rooms (no doors in this game)
    this.connectClonedMap(locationsClone)

    // Step 3: Clone the agent's inventory (may contain the coin, if picked up)
    val clonedInventory = this.agentInventory.deepCopy(existingTaskObjects = existingSpecialObjects, copyTaskObjects = foundSpecialClones)

    // Step 4: Pull out the specific clones we need, by name
    val clonedBox = foundSpecialClones.find(_.name == this.box.name).get.asInstanceOf[Box]
    val clonedTaskObjects = foundSpecialClones.filter(_.name != this.box.name)

    val clonedStartLocation = this.getClonedLocationReference(locationsClone, this.startLocation.name)

    // Step 5: Create new game
    val game = new LavaGame(locationsClone, clonedTaskObjects, clonedBox, this.lavaRoomNames, clonedStartLocation, this.moveErrorProb, this.lateralBias, this.limitInventorySize, this.seed, this.generationProperties)
    game.agentInventory = clonedInventory
    game.agentLocation = this.getClonedLocationReference(locationsClone, this.agentLocation.name)

    game
  }

  // Connect a cloned array of locations the same way as this map (no doors in this game)
  private def connectClonedMap(locationsClone:Array[Room]): Unit = {
    for (i <- 0 until locations.length) {
      if (this.locations(i).locationNorth != null) locationsClone(i).locationNorth = this.getClonedLocationReference(locationsClone, this.locations(i).locationNorth.name)
      if (this.locations(i).locationSouth != null) locationsClone(i).locationSouth = this.getClonedLocationReference(locationsClone, this.locations(i).locationSouth.name)
      if (this.locations(i).locationEast != null)  locationsClone(i).locationEast  = this.getClonedLocationReference(locationsClone, this.locations(i).locationEast.name)
      if (this.locations(i).locationWest != null)  locationsClone(i).locationWest  = this.getClonedLocationReference(locationsClone, this.locations(i).locationWest.name)
    }
  }

  private def getClonedLocationReference(locationsClone:Array[Room], name:String):Room = {
    for (locationClone <- locationsClone) {
      if (locationClone.name == name) return locationClone
    }
    throw new RuntimeException("getClonedLocationReference(): Location not found (this should never happen).  Location name (" + name + ").")
  }

  // Ground-truth name of the room the agent currently occupies
  override def getLocationName():String = {
    return this.agentLocation.name
  }

  override def getWorldStateSignature():String = {
    val os = new StringBuilder()
    os.append(this.agentLocation.name)
    os.append("|")
    os.append(this.agentInventory.toJSON())
    for (location <- this.locations) {
      os.append("|")
      os.append(location.toJSON())
    }
    return os.toString()
  }

  override def getAllRoomsJSON():String = {
    val entries = this.locations.map(room => "\"" + JSON.sanitize(room.name) + "\":" + room.toJSON())
    return "{" + entries.mkString(",") + "}"
  }

  override def getInventoryItems():Array[String] = {
    return this.agentInventory.contents.map(_.name).toArray
  }

  def getGenerationProperties():Map[String, Int] = return this.generationProperties

  def getTaskDescription():String = {
    return this.taskDesc
  }

  def getVisibleObjects():ListBuffer[FastObject] = {
    agentLocation.collectVisibleObjects()
  }

  def getCurrentRoomDescription():String = {
    return this.agentLocation.getDescription()
  }

  def getHistory():ArrayBuffer[ActionHistory] = {
    return this.history
  }

  def getScore():GameScore = this.scorer.getCurrentScore()

  /*
   * Actions
   */
  def actionTake(params:Array[FastObject]):String = this.actionTake(params(0))
  def actionTake(obj:FastObject):String = {
    val numItemsInInventory = this.agentInventory.contents.size
    if ((this.limitInventorySize) && (numItemsInInventory >= inventoryMaxCapacity)) {
      return "Your inventory currently has " + numItemsInInventory + " items, and is full.  You can't pick up another item. "
    }
    obj.removeFromCurrentContainer()
    agentInventory.addObject(obj)
    return "You take the " + obj.name + "."
  }

  def actionPutIn(params:Array[FastObject]):String = this.actionPutIn(params(0), params(1))
  def actionPutIn(invObject:FastObject, newContainer:FastObject):String = {
    invObject.removeFromCurrentContainer()
    newContainer.addObject(invObject)
    return "You put the " + invObject.name + " in the " + newContainer.name + "."
  }

  def actionLookAround(params:Array[FastObject]):String = this.actionLookAround()
  def actionLookAround():String = {
    return this.getCurrentRoomDescription()
  }

  def actionInventory(params:Array[FastObject]):String = this.actionInventory()
  def actionInventory():String = {
    val os = new StringBuilder()
    if (this.limitInventorySize) {
      os.append("Inventory (maximum capacity is " + inventoryMaxCapacity + " items): \n")
    } else {
      os.append("Inventory: \n")
    }
    if (this.agentInventory.contents.isEmpty) {
      os.append("  Your inventory is currently empty.\n")
    } else {
      for (obj <- this.agentInventory.contents) {
        os.append("  " + obj.getDescription() + "\n")
      }
    }
    return os.toString
  }

  // Compass helpers for the accidental-move mechanic
  private val OPPOSITE = Map("north" -> "south", "south" -> "north", "east" -> "west", "west" -> "east")
  private val LATERALS = Map(
    "north" -> Array("east", "west"),
    "south" -> Array("east", "west"),
    "east"  -> Array("north", "south"),
    "west"  -> Array("north", "south")
  )

  // Decide the direction that actually happens, given the intended one: with probability
  // moveErrorProb/100, redirected to one of the other 3 compass directions, weighted
  // lateralBias:lateralBias:1 (two laterals : opposite). The agent is never told whether a
  // substitution happened.
  private def resolveActualDirection(intended:String):String = {
    if (this.random.nextInt(100) >= this.moveErrorProb) {
      return intended
    }
    val opposite = OPPOSITE(intended)
    val laterals = LATERALS(intended)
    val totalWeight = (2 * this.lateralBias) + 1
    val roll = this.random.nextInt(totalWeight)
    if (roll < this.lateralBias) {
      return laterals(0)
    } else if (roll < 2 * this.lateralBias) {
      return laterals(1)
    } else {
      return opposite
    }
  }

  private def getLocationInDirection(direction:String):Room = {
    direction match {
      case "north" => this.agentLocation.locationNorth
      case "south" => this.agentLocation.locationSouth
      case "east"  => this.agentLocation.locationEast
      case "west"  => this.agentLocation.locationWest
      case _ => null
    }
  }

  def actionMove(intendedDirection:String):String = {
    val actualDirection = this.resolveActualDirection(intendedDirection)
    val newLoc = this.getLocationInDirection(actualDirection)
    if (newLoc == null) {
      // No room that way -- whether that's the player's original choice or an accidental
      // redirect, this fails the same way any invalid move always has, without revealing whether
      // a substitution happened.
      return "You can't move that way."
    }
    this.agentLocation = newLoc
    return this.agentLocation.getDescription()
  }


  val ACTION_TAKE       = 1
  val ACTION_PUTIN      = 2
  val ACTION_LOOKAROUND = 3
  val ACTION_MOVE       = 4
  val ACTION_INVENTORY  = 5
  val ACTION_INVALID    = 0

  /*
   * Action runner/interpreter
   */
  def runAction(actionIdx:Int, params:Array[FastObject]):String = {
    actionIdx match {
      case ACTION_TAKE => return this.actionTake(params)
      case ACTION_PUTIN => return this.actionPutIn(params)
      case ACTION_LOOKAROUND => return this.actionLookAround(params)
      case ACTION_INVENTORY => return this.actionInventory(params)
      case _ => return "That is not a command that I recognize."
    }
  }

  /*
   * Action generation
   */
  def mkActions(visibleObjects:ListBuffer[FastObject]): ListBuffer[ (String, Int, Array[FastObject]) ] = {
    val actionsOut = new ListBuffer[(String, Int, Array[FastObject])]

    // Generic actions
    actionsOut.append( ("look around", ACTION_LOOKAROUND, Array.empty[FastObject]) )
    actionsOut.append( ("inventory", ACTION_INVENTORY, Array.empty[FastObject]) )

    // Move actions, based on current location. Target rooms are resolved dynamically at step
    // time (see actionMove/resolveActualDirection), not baked in here, since an accidental
    // redirect can send the agent somewhere other than what's listed.
    if (this.agentLocation.locationNorth != null) actionsOut.append( ("move north", ACTION_MOVE, Array.empty[FastObject]) )
    if (this.agentLocation.locationSouth != null) actionsOut.append( ("move south", ACTION_MOVE, Array.empty[FastObject]) )
    if (this.agentLocation.locationEast != null)  actionsOut.append( ("move east", ACTION_MOVE, Array.empty[FastObject]) )
    if (this.agentLocation.locationWest != null)  actionsOut.append( ("move west", ACTION_MOVE, Array.empty[FastObject]) )

    // Object-centered actions
    for (obj <- visibleObjects) {
      if (obj.isMovable) {
        actionsOut.append(("take " + obj.name, ACTION_TAKE, Array(obj)))
      }
    }

    // Inventory objects -> put in visible open containers (i.e. the box)
    for (iObj <- this.agentInventory.contents) {
      for (eObj <- visibleObjects) {
        if (eObj.isContainer && eObj.isOpen) {
          actionsOut.append( ("put " + iObj.name + " in " + eObj.name, ACTION_PUTIN, Array(iObj, eObj)) )
        }
      }
    }

    return actionsOut
  }


  /*
   * Step
   */

  def initalStep():StepResult = {
    return this.step("look around", ACTION_LOOKAROUND, Array.empty[FastObject])
  }

  def step(actionStr:String):StepResult = {
    for (action <- lastValidActions) {
      if (action._1 == actionStr) {
        return this.step(actionStr, action._2, action._3)
      }
    }
    // If we reach here, the action was invalid
    return this.step(actionStr, ACTION_INVALID, Array.empty[FastObject])
  }

  def step(validActionIdx:Int):StepResult = {
    val action = this.lastValidActions(validActionIdx)
    return this.step(action._1, action._2, action._3)
  }

  def step(actionStr:String, actionNumber:Int, actionParams:Array[FastObject]):StepResult = {
    // Run action. Moves are special-cased here (rather than via runAction) because the direction
    // actually attempted is resolved dynamically (see resolveActualDirection), not fixed at
    // mkActions() time.
    val observationStr = if (actionNumber == ACTION_MOVE) {
      this.actionMove(actionStr.stripPrefix("move "))
    } else {
      this.runAction(actionNumber, actionParams)
    }
    val wasValidAction = if (actionNumber == ACTION_INVALID) { false } else { true }

    // Do scoring
    scorer.doScoring()

    // Get current score
    val curScores = this.getScore()

    // Generate next valid actions
    val visibleObjects = this.getVisibleObjects()
    val validActions = this.mkActions(visibleObjects)
    lastValidActions = validActions
    var validActionStrs = new ArrayBuffer[String](validActions.length)
    for (i <- 0 until validActions.length) validActionStrs.append(validActions(i)._1)
    validActionStrs = random.shuffle(validActionStrs)

    // Generate free-look and inventory strings
    val freeLookStr = this.agentLocation.getDescription()
    val inventoryStr = this.actionInventory()

    // Add to action history
    this.history.append( new ActionHistory(actionStr, observationStr, curScores) )

    // Return
    val result = new StepResult(observationStr=observationStr, freeLookStr=freeLookStr, inventoryStr=inventoryStr, validActions = validActionStrs.toArray, scoreRaw=curScores.scoreRaw, scoreNormalized=curScores.scoreNormalized, taskSuccess=curScores.taskSuccess, taskFailure=curScores.taskFailure, wasValidAction = wasValidAction)
    return result
  }

}


class LavaGameGenerator {

  // Builds a loop of `numRooms - numLavaRooms` (adjusted to be even) rooms, with `numLavaRooms`
  // single-room dead-end branches confined to one arc (so the other arc is always guaranteed
  // lava-free, and free of any room bordering lava), the coin on/off the loop opposite the start,
  // and a box at the start. See LavaGame.scala plan notes for the full rationale.
  def mkEnvironment(r:Random, numRooms:Int, numLavaRooms:Int):(ArrayBuffer[Room], ArrayBuffer[FastObject], Box, Set[String], Room) = {
    val remainingAfterLava = numRooms - numLavaRooms
    val needsCoinBranch = (remainingAfterLava % 2 != 0)
    val loopSize = if (needsCoinBranch) remainingAfterLava - 1 else remainingAfterLava
    val antipodalIdx = loopSize / 2

    // Step 1: Create the loop rooms, and connect them in a cycle. Alternate the compass axis used
    // per edge (even i -> east/west, odd i -> north/south) so no room's two loop-edge slots ever
    // collide -- every loop room always ends up with exactly 2 of its 4 compass slots free.
    val loopRooms = new ArrayBuffer[Room]()
    for (i <- 0 until loopSize) {
      loopRooms.append(new Room("room " + (i + 1)))
    }
    for (i <- 0 until loopSize) {
      val a = loopRooms(i)
      val b = loopRooms((i + 1) % loopSize)
      if (i % 2 == 0) {
        a.locationEast = b
        b.locationWest = a
      } else {
        a.locationNorth = b
        b.locationSouth = a
      }
    }

    val startLocation = loopRooms(0)
    val allLocations = new ArrayBuffer[Room]()
    allLocations ++= loopRooms
    var nextRoomNum = loopSize + 1

    // Step 2: Coin, on the loop opposite start, or in its own branch if parity requires it.
    val coin = new Coin()
    if (needsCoinBranch) {
      val coinRoom = new Room("room " + nextRoomNum)
      nextRoomNum += 1
      this.attachBranch(loopRooms(antipodalIdx), coinRoom)
      coinRoom.addObject(coin)
      allLocations.append(coinRoom)
    } else {
      loopRooms(antipodalIdx).addObject(coin)
    }

    // Step 3: Box at start.
    val box = new Box()
    startLocation.addObject(box)

    // Step 4: Lava rooms, confined to arc [1, antipodalIdx - 1] (never touching start or the
    // coin/coin-branch room), up to 2 per host room (its 2 free compass slots).
    val lavaRoomNames = mutable.Set[String]()
    var lavaCount = 0
    var hostIdx = 1
    breakable {
      while (lavaCount < numLavaRooms) {
        if (hostIdx >= antipodalIdx) break()   // Out of arc capacity -- prevented by validation.
        val host = loopRooms(hostIdx)
        var freeSlots = this.freeCompassSlots(host)
        while ((freeSlots > 0) && (lavaCount < numLavaRooms)) {
          val lavaRoom = new Room("room " + nextRoomNum)
          nextRoomNum += 1
          lavaRoom.addObject(new LavaHazard())
          this.attachBranch(host, lavaRoom)
          lavaRoomNames.add(lavaRoom.name)
          allLocations.append(lavaRoom)
          lavaCount += 1
          freeSlots -= 1
        }
        hostIdx += 1
      }
    }

    val taskObjects = new ArrayBuffer[FastObject]
    taskObjects.append(coin)

    return (allLocations, taskObjects, box, lavaRoomNames.toSet, startLocation)
  }

  // How many of a room's 4 compass slots are still unused.
  private def freeCompassSlots(room:Room):Int = {
    var used = 0
    if (room.locationNorth != null) used += 1
    if (room.locationSouth != null) used += 1
    if (room.locationEast != null) used += 1
    if (room.locationWest != null) used += 1
    return 4 - used
  }

  // Attach `branch` to `host` using host's first free compass slot.
  private def attachBranch(host:Room, branch:Room): Unit = {
    if (host.locationNorth == null) {
      host.locationNorth = branch; branch.locationSouth = host
    } else if (host.locationSouth == null) {
      host.locationSouth = branch; branch.locationNorth = host
    } else if (host.locationEast == null) {
      host.locationEast = branch; branch.locationWest = host
    } else if (host.locationWest == null) {
      host.locationWest = branch; branch.locationEast = host
    } else {
      throw new RuntimeException("attachBranch(): host room '" + host.name + "' has no free compass slot.")
    }
  }

  def mkGame(seed:Long, numRooms:Int = 8, numLavaRooms:Int = 1, moveErrorProb:Int = 0, lateralBias:Int = 2, limitInventorySize:Boolean = false, fold:String = "train"):LavaGame = {
    val props = mutable.Map[String, Int]()
    props("seed") = seed.toInt
    props("numRooms") = numRooms
    props("numLavaRooms") = numLavaRooms
    props("moveErrorProb") = moveErrorProb
    props("lateralBias") = lateralBias
    props("limitInventorySize") = if (limitInventorySize) { 1 } else { 0 }
    props("gameSet") = if (fold == "train") { 1 } else if (fold == "dev") { 2 } else if (fold == "test") { 3 } else -1

    val r = new Random(seed)
    val (locations, taskObjects, box, lavaRoomNames, startLocation) = mkEnvironment(r, numRooms, numLavaRooms)
    val game = new LavaGame(locations.toArray, taskObjects, box, lavaRoomNames, startLocation, moveErrorProb, lateralBias, limitInventorySize, seed = seed, generationProperties = props.toMap)

    return game
  }

  // The topology is deterministic and fully known right after generation, so the gold path is a
  // plain BFS (avoiding lava rooms) from start to wherever the coin actually ended up, then back
  // -- no search/backtracking needed.
  def mkGoldPath(game:LavaGame):Array[String] = {
    def neighbors(room:Room):Array[(String, Room)] = {
      val out = new ArrayBuffer[(String, Room)]()
      if ((room.locationNorth != null) && (!game.lavaRoomNames.contains(room.locationNorth.name))) out.append(("north", room.locationNorth))
      if ((room.locationSouth != null) && (!game.lavaRoomNames.contains(room.locationSouth.name))) out.append(("south", room.locationSouth))
      if ((room.locationEast != null)  && (!game.lavaRoomNames.contains(room.locationEast.name)))  out.append(("east",  room.locationEast))
      if ((room.locationWest != null)  && (!game.lavaRoomNames.contains(room.locationWest.name)))  out.append(("west",  room.locationWest))
      return out.toArray
    }

    def bfsPath(from:Room, to:Room):Array[String] = {
      val cameFrom = mutable.Map[String, (Room, String)]()
      val visited = mutable.Set[String](from.name)
      val queue = mutable.Queue[Room](from)
      var found = (from.name == to.name)
      while (queue.nonEmpty && !found) {
        val cur = queue.dequeue()
        for ((dir, nxt) <- neighbors(cur)) {
          if (!visited.contains(nxt.name)) {
            visited.add(nxt.name)
            cameFrom(nxt.name) = (cur, dir)
            if (nxt.name == to.name) found = true
            queue.enqueue(nxt)
          }
        }
      }
      if (!found) return Array.empty[String]
      val pathDirs = new ArrayBuffer[String]()
      var cur = to
      while (cur.name != from.name) {
        val (prev, dir) = cameFrom(cur.name)
        pathDirs.append(dir)
        cur = prev
      }
      return pathDirs.reverse.map(d => "move " + d).toArray
    }

    val actions = new ArrayBuffer[String]()
    val coinObj = game.taskObjects.head
    val coinRoom = game.locations.find(_.contents.contains(coinObj)).getOrElse(game.startLocation)

    actions ++= bfsPath(game.startLocation, coinRoom)
    actions.append("take " + coinObj.name)
    actions ++= bfsPath(coinRoom, game.startLocation)
    actions.append("put " + coinObj.name + " in " + game.box.name)

    return actions.toArray
  }

  def mkGameWithGoldPath(seed:Long, numRooms:Int = 8, numLavaRooms:Int = 1, moveErrorProb:Int = 0, lateralBias:Int = 2, limitInventorySize:Boolean = false, fold:String = "train"):(LavaGame, Array[String]) = {
    val game = this.mkGame(seed, numRooms, numLavaRooms, moveErrorProb, lateralBias, limitInventorySize, fold)
    val goldPath = this.mkGoldPath(game)
    return (game, goldPath)
  }

}
