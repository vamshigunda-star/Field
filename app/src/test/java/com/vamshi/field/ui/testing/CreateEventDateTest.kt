package com.vamshi.field.ui.testing

import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.vamshi.field.data.storage.CustomPresetsStore
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.model.people.GroupCategory
import com.vamshi.field.domain.model.standards.FitnessTest
import com.vamshi.field.domain.model.standards.RecommendationCategory
import com.vamshi.field.domain.model.standards.RecommendationTestLink
import com.vamshi.field.domain.model.testing.EventDate
import com.vamshi.field.domain.repository.RecommendationRepository
import com.vamshi.field.domain.usecase.standards.FakeStandardsRepository
import com.vamshi.field.domain.usecase.standards.GetRecommendationsUseCase
import com.vamshi.field.domain.usecase.standards.GetTestLibraryUseCase
import com.vamshi.field.domain.usecase.testing.CreateEventUseCase
import com.vamshi.field.domain.usecase.testing.FakePeopleRepository
import com.vamshi.field.domain.usecase.testing.FakeTestingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** Create Testing Event's test date. Spec: specs/2026-12-24-testing-event-date-picker.md. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CreateEventDateTest {

    private val dispatcher = StandardTestDispatcher()
    private val standards = FakeStandardsRepository()
    private val people = FakePeopleRepository()
    private val testing = FakeTestingRepository()
    private val sprint = FitnessTest(id = "t1", categoryId = "cat_speed", name = "Sprint", unit = "seconds", isHigherBetter = false)
    private val group = Group(id = "g1", name = "Grade 8A", location = null, cycle = null, category = GroupCategory.TEAM)

    private val zone = ZoneId.of("America/New_York") // west of UTC: where a UTC/local mix-up shifts the day
    private var now = ZonedDateTime.of(2026, 12, 24, 20, 15, 0, 0, zone).toInstant().toEpochMilli()

    private fun pickerValue(day: LocalDate) = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        standards.givenTests(sprint)
        people.givenGroupWithAthletes(group, emptyList())
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `defaults to today`() = runTest(dispatcher) {
        val vm = viewModel()
        assertTrue(vm.uiState.value.isEventDateToday)
        assertFalse(vm.uiState.value.isDatePickerOpen)
    }

    @Test
    fun `picking an earlier day backdates it and closes the picker`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onAction(CreateEventAction.OpenDatePicker)
        assertTrue(vm.uiState.value.isDatePickerOpen)

        vm.onAction(CreateEventAction.SelectEventDate(pickerValue(LocalDate.of(2026, 12, 14))))

        val state = vm.uiState.value
        assertFalse(state.isDatePickerOpen)
        assertFalse(state.isEventDateToday)
        assertEquals(LocalDate.of(2026, 12, 14), EventDate.localDay(state.eventDate, zone))
        assertEquals(LocalTime.of(20, 15), EventDate.localTime(state.eventDate, zone))
    }

    @Test
    fun `picking today again goes back to today`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onAction(CreateEventAction.SelectEventDate(pickerValue(LocalDate.of(2026, 12, 14))))
        vm.onAction(CreateEventAction.SelectEventDate(pickerValue(LocalDate.of(2026, 12, 24))))
        assertTrue(vm.uiState.value.isEventDateToday)
        assertEquals(now, vm.uiState.value.eventDate)
    }

    @Test
    fun `start saves the chosen date`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onAction(CreateEventAction.SelectGroup("g1"))
        vm.onAction(CreateEventAction.SetEventName("Term 1"))
        vm.onAction(CreateEventAction.ToggleTest("t1"))
        vm.onAction(CreateEventAction.SelectEventDate(pickerValue(LocalDate.of(2026, 12, 1))))

        vm.onAction(CreateEventAction.CreateEvent)
        advanceUntilIdle()

        val saved = testing.getAllEvents().first().single()
        assertEquals(LocalDate.of(2026, 12, 1), EventDate.localDay(saved.date, zone))
    }

    @Test
    fun `start on today stamps the moment Start is tapped`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onAction(CreateEventAction.SelectGroup("g1"))
        vm.onAction(CreateEventAction.SetEventName("Term 1"))
        vm.onAction(CreateEventAction.ToggleTest("t1"))
        now += 10 * 60_000L // the coach spent ten minutes choosing tests

        vm.onAction(CreateEventAction.CreateEvent)
        advanceUntilIdle()

        assertEquals(now, testing.getAllEvents().first().single().date)
    }

    private fun viewModel() = CreateEventViewModel(
        peopleRepository = people,
        getTestLibrary = GetTestLibraryUseCase(standards),
        getRecommendations = GetRecommendationsUseCase(object : RecommendationRepository {
            override fun getRecommendationCategories(): Flow<List<RecommendationCategory>> = flowOf(emptyList())
            override fun getRecommendedTests(categoryId: String): Flow<List<FitnessTest>> = flowOf(emptyList())
            override suspend fun importRecommendations(
                categories: List<RecommendationCategory>,
                links: List<RecommendationTestLink>
            ) = Unit
            override suspend fun clearAllRecommendations() = Unit
        }),
        createEventUseCase = CreateEventUseCase(testing).apply { clock = { now } },
        customPresetsStore = CustomPresetsStore(ApplicationProvider.getApplicationContext()),
        savedStateHandle = SavedStateHandle()
    ).apply {
        clock = { now }
        zoneId = zone
    }
}
