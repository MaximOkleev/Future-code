package ru.futurecode.domain.service

import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.ReportGroup
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.repository.UnitOfWork

class StatisticsUseCases(unitOfWork: UnitOfWork) : StatisticsService {
    private val transaction = DomainTransactions(unitOfWork)

    override suspend fun report(goalId: Long?) = transaction.read {
        goals.list()
            .filter { it.status == GoalStatus.ACTIVE && (goalId == null || it.id == goalId) }
            .sortedWith(compareBy({ it.deadline }, { it.id }))
            .map { goal ->
                val stages = tasks.list(goal.id).sortedBy(Task::position)
                ReportGroup(
                    goal = goal,
                    tasks = stages,
                    progress = progressPercent(stages),
                    currentTaskId = stages.firstOrNull { !it.completed }?.id,
                )
            }
    }
}
