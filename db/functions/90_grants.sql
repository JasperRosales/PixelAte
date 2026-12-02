-- What the desktop app's own role (pixelate_app) may do. The app ships with this
-- role's credentials, never the owner's, so the grants below are the whole
-- attack surface: read the public menu, call these functions, nothing else.
-- `./gradlew dbMigrate` creates the role before running this file.

revoke all on all tables in schema public from pixelate_app;
revoke all on all sequences in schema public from pixelate_app;
revoke execute on all functions in schema public from public;

grant usage on schema public to pixelate_app;
grant select on stalls, menu_items, services to pixelate_app;

grant execute on function
  hub_place_order(jsonb),
  hub_order_status(text),
  hub_board(),
  hub_slots(int, date),
  hub_book(jsonb),
  hub_booking_status(text),
  hub_login(text, text),
  hub_logout(uuid),
  vendor_queue(uuid),
  vendor_set_ticket(uuid, bigint, text),
  vendor_save_item(uuid, jsonb),
  vendor_delete_item(uuid, int),
  vendor_set_open(uuid, boolean),
  vendor_bookings(uuid, date),
  vendor_set_booking(uuid, bigint, text),
  vendor_save_service(uuid, jsonb),
  admin_report(uuid, date, date),
  admin_stalls(uuid),
  admin_set_stall_open(uuid, int, boolean),
  admin_reset_password(uuid, int, text)
to pixelate_app;
