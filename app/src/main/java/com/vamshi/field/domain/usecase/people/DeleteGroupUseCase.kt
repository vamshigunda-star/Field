package com.vamshi.field.domain.usecase.people

import com.vamshi.field.domain.model.demo.DemoDataIds
import com.vamshi.field.domain.model.demo.SampleDataLockedException
import com.vamshi.field.domain.model.people.Group
import com.vamshi.field.domain.repository.PeopleRepository
import javax.inject.Inject

class DeleteGroupUseCase @Inject constructor(
    private val repository: PeopleRepository
) {
    suspend operator fun invoke(group: Group): Result<Unit> {
        if (DemoDataIds.isSampleGroup(group.id)) return Result.failure(SampleDataLockedException())
        return runCatching {
            repository.deleteGroup(group)
        }
    }
}
