package ru.futurecode.data

import java.sql.Statement

internal fun validateRestoreContent(statement: Statement, version: Int) {
    fun rejectRows(sql: String, message: String) {
        statement.executeQuery(sql).use { rows -> require(!rows.next()) { message } }
    }
    rejectRows("""SELECT 1 FROM goals WHERE title IS NULL OR length(trim(title))=0
        OR status IS NULL OR status NOT IN ('CREATED','ACTIVE','COMPLETED','CANCELLED')
        OR typeof(deadline)!='integer' OR typeof(created_at)!='integer'
        OR (status='COMPLETED' AND typeof(completed_at)!='integer')
        OR (status!='COMPLETED' AND completed_at IS NOT NULL) LIMIT 1""",
        "В резервной копии есть некорректные цели.")
    rejectRows("""SELECT 1 FROM tasks t LEFT JOIN goals g ON g.id=t.goal_id
        WHERE g.id IS NULL OR t.title IS NULL OR length(trim(t.title))=0
        OR typeof(t.deadline)!='integer' OR t.deadline>g.deadline
        OR typeof(t.position)!='integer' OR t.position<0
        OR typeof(t.completed)!='integer' OR t.completed NOT IN (0,1)
        OR (t.completed=1 AND typeof(t.completed_at)!='integer')
        OR (t.completed=0 AND t.completed_at IS NOT NULL) LIMIT 1""",
        "В резервной копии есть некорректные этапы.")
    rejectRows("""SELECT 1 FROM (
        SELECT position, deadline, completed,
               lag(position) OVER (PARTITION BY goal_id ORDER BY position,id) AS prev_position,
               lag(deadline) OVER (PARTITION BY goal_id ORDER BY position,id) AS prev_deadline,
               lag(completed) OVER (PARTITION BY goal_id ORDER BY position,id) AS prev_completed
        FROM tasks
    ) WHERE position=prev_position OR deadline<=prev_deadline OR (completed=1 AND prev_completed=0) LIMIT 1""",
        "В резервной копии нарушена последовательность этапов.")
    rejectRows("""SELECT 1 FROM goals g WHERE g.status='COMPLETED' AND
        (NOT EXISTS (SELECT 1 FROM tasks t WHERE t.goal_id=g.id)
        OR EXISTS (SELECT 1 FROM tasks t WHERE t.goal_id=g.id AND t.completed=0)) LIMIT 1""",
        "В резервной копии завершённая цель имеет невыполненные этапы.")
    if (version >= 3) {
        rejectRows("SELECT 1 FROM tasks WHERE typeof(reminder_generation)!='integer' OR reminder_generation<0 LIMIT 1",
            "В резервной копии нарушены поколения задач.")
        rejectRows("""SELECT 1 FROM reminders r JOIN tasks t ON r.task_id=t.id
            WHERE typeof(r.generation)!='integer' OR r.generation<0 OR r.generation>t.reminder_generation LIMIT 1""",
            "В резервной копии нарушены поколения уведомлений.")
    }
}
