ALTER TABLE `campus_building_submission`
  MODIFY COLUMN `user_id` INT NULL,
  ADD COLUMN `submitter_student_id` VARCHAR(32) DEFAULT NULL,
  ADD COLUMN `submitter_name` VARCHAR(50) DEFAULT NULL,
  ADD COLUMN `submitter_phone` VARCHAR(11) DEFAULT NULL,
  ADD COLUMN `pending_submitter` VARCHAR(44) GENERATED ALWAYS AS (
    CASE WHEN `status` = 'pending' THEN CONCAT(`submitter_student_id`, ':', `submitter_phone`) END
  ) VIRTUAL,
  ADD UNIQUE KEY `uk_campus_building_pending_submitter` (`building_id`, `pending_submitter`);
