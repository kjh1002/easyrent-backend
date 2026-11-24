CREATE TRIGGER admin_logs_no_delete BEFORE DELETE ON admin_logs
FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'admin_logs rows cannot be deleted';

CREATE TRIGGER admin_logs_immutable BEFORE UPDATE ON admin_logs
FOR EACH ROW SET
  NEW.id = OLD.id,
  NEW.created_at = OLD.created_at,
  NEW.action_type = OLD.action_type,
  NEW.admin_user_id = OLD.admin_user_id,
  NEW.description = OLD.description,
  NEW.request_detail = OLD.request_detail,
  NEW.target_id = OLD.target_id,
  NEW.target_type = OLD.target_type,
  NEW.ip_address = OLD.ip_address;
