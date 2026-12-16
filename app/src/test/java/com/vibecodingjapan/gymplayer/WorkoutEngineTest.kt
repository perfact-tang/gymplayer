package com.vibecodingjapan.gymplayer

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class WorkoutEngineTest {
  @Test
  fun machineDefaultsToThreeSets() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋")
    val state = TrainingMachineState(machine)

    assertEquals(3, state.machine.targetSets)
    assertEquals(1, state.activeSet)
  }

  @Test
  fun completedSetAdvancesHistory() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋")
    val set = WorkoutSet(sessionId = "s1", machineId = machine.id, machineNumber = "3", machineName = machine.name, setIndex = 1, weightKg = 40, reps = 10)
    val state = TrainingMachineState(machine, completedSets = listOf(set), activeSet = 2)

    assertEquals(1, state.completedSets.size)
    assertEquals(2, state.activeSet)
  }

  @Test
  fun machineWeightDisplayFollowsSelectedUnit() {
    assertEquals(100, displayWeightFromLb(100, WeightUnit.LB))
    assertEquals(45, displayWeightFromLb(100, WeightUnit.KG))
  }

  @Test
  fun bodyWeightDisplayRemainsKilograms() {
    val session = WorkoutSession(uid = "local", weightKg = 72.5, muscleMassKg = 31.2)

    assertEquals("72.5 kg", session.weightKg?.let { "%.1f kg".format(it) })
    assertEquals("31.2 kg", session.muscleMassKg?.let { "%.1f kg".format(it) })
  }

  @Test
  fun smartDefaultWeightUsesMaxWeightFromMostRecentMachineSession() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋", defaultWeight = 40)
    val oldSession = WorkoutSession(id = "old", uid = "local", startedAt = LocalDateTime.parse("2026-01-01T10:00:00"))
    val recentSession = WorkoutSession(id = "recent", uid = "local", startedAt = LocalDateTime.parse("2026-01-08T10:00:00"))
    val sets =
      listOf(
        WorkoutSet(sessionId = "old", machineId = machine.id, machineNumber = "3", machineName = machine.name, setIndex = 1, weightKg = 210, reps = 8),
        WorkoutSet(sessionId = "recent", machineId = machine.id, machineNumber = "3", machineName = machine.name, setIndex = 1, weightKg = 190, reps = 10),
        WorkoutSet(sessionId = "recent", machineId = machine.id, machineNumber = "3", machineName = machine.name, setIndex = 2, weightKg = 170, reps = 10),
        WorkoutSet(sessionId = "recent", machineId = machine.id, machineNumber = "3", machineName = machine.name, setIndex = 3, weightKg = 150, reps = 10),
      )

    assertEquals(190, defaultWeightLbForMachine(machine, listOf(oldSession, recentSession), sets))
  }

  @Test
  fun smartDefaultWeightFallsBackToMachineDefaultWithoutHistory() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋", defaultWeight = 40)

    assertEquals(40, defaultWeightLbForMachine(machine, emptyList(), emptyList()))
  }

  @Test
  fun currentTrainingWeightUsesManualPanelValueInsteadOfMachineHistory() {
    val machine = Machine("m1", "3", "側推胸机", "胸", "🏋", defaultWeight = 40)
    val recentSession = WorkoutSession(id = "recent", uid = "local", startedAt = LocalDateTime.parse("2026-01-08T10:00:00"))
    val historicalSet =
      WorkoutSet(
        sessionId = recentSession.id,
        machineId = machine.id,
        machineNumber = machine.number,
        machineName = machine.name,
        setIndex = 1,
        weightKg = 190,
        reps = 10,
      )
    val state =
      AppState(
        selectedMachine = machine,
        sessions = listOf(recentSession),
        savedSets = listOf(historicalSet),
        trainingWeightInput = "200",
      )

    assertEquals(200, state.currentTrainingWeight())
  }

  @Test
  fun activeCategoryFiltersGymAndHomeMachinesSeparately() {
    val gymMachine = Machine("m1", "8", "チェストプレス", "胸", "🦅", category = MachineCategory.GYM)
    val homeMachine = Machine("h1", "101", "ダンベルフロアプレス", "胸", "🏠", category = MachineCategory.HOME)
    val gymState = AppState(machines = listOf(gymMachine, homeMachine), trainingMenuCategory = MachineCategory.GYM)
    val homeState = gymState.copy(trainingMenuCategory = MachineCategory.HOME)

    assertEquals(listOf(gymMachine), gymState.machinesForActiveCategory)
    assertEquals(listOf(homeMachine), homeState.machinesForActiveCategory)
    assertEquals(MachineCategory.HOME, MachineCategory.fromCode("home"))
    assertEquals(MachineCategory.GYM, MachineCategory.fromCode(null))
  }
}
