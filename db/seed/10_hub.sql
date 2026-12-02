-- Starter data for City Hub, Poblacion 4, Calaca. Run with `./gradlew dbSeed`.
-- Stall names are the hub's tenants. Menus, prices and services are SAMPLES:
-- replace them with each stall's real list after the owner interviews.
-- Safe to re-run: stalls are matched by slug, and a stall's menu is only
-- filled in while it is still empty, so vendor edits are never overwritten.

insert into stalls (slug, name, kind, tagline, color, queue_prefix, chairs, opens_at, closes_at, sort) values
  ('kape-at-keso',  'Kape at Keso',               'food',    'Barako coffee and cheesy bakes', '#B7791F', 'K', 1, '08:00', '21:00', 1),
  ('trattoria-pagi','Trattoria Pagi',             'food',    'Pasta and flatbreads',           '#2370CD', 'T', 1, '10:00', '21:00', 2),
  ('grilliant',     'Grilliant Shawarma Station', 'food',    'Shawarma off the spit',          '#D64545', 'G', 1, '10:00', '22:00', 3),
  ('nailrina',      'Nailrina Beauty Studio',     'service', 'Nails, spa and polish',          '#1F8A70', 'N', 2, '10:00', '20:00', 4)
on conflict (slug) do update
  set name = excluded.name, kind = excluded.kind, tagline = excluded.tagline, color = excluded.color,
      queue_prefix = excluded.queue_prefix, chairs = excluded.chairs, sort = excluded.sort;

insert into menu_items (stall_id, name, description, category, price_cents, stock, prep_minutes, sort)
select s.id, m.name, m.description, m.category, m.price * 100, m.stock, m.prep, m.sort
from stalls s
join (values
  ('kape-at-keso', 'Kapeng Barako',         'Brewed Batangas barako, strong and smooth', 'Coffee', 75,  null::int, 4, 1),
  ('kape-at-keso', 'Iced Spanish Latte',    'Espresso, milk and condensed milk over ice', 'Coffee', 120, null, 5, 2),
  ('kape-at-keso', 'Calamansi Cooler',      'Fresh calamansi, honey and soda',            'Drinks', 70,  null, 3, 3),
  ('kape-at-keso', 'Cheese Pandesal (3)',   'Warm pandesal with melted queso',            'Bakes',  60,  24,   3, 4),
  ('kape-at-keso', 'Keso de Bola Toast',    'Thick toast, butter and Edam',               'Bakes',  95,  null, 6, 5),
  ('kape-at-keso', 'Ube Cheese Roll',       'Soft ube roll with cheese filling',          'Bakes',  65,  12,   2, 6),

  ('trattoria-pagi', 'Classic Carbonara',       'Creamy sauce, bacon and parmesan',         'Pasta',      165, null, 12, 1),
  ('trattoria-pagi', 'Spaghetti Bolognese',     'Slow-cooked beef and tomato ragu',          'Pasta',      150, null, 12, 2),
  ('trattoria-pagi', 'Truffle Mushroom Pasta',  'Mushrooms, cream and truffle oil',          'Pasta',      185, 10,   14, 3),
  ('trattoria-pagi', 'Margherita Flatbread',    'Tomato, mozzarella and basil',              'Flatbreads', 199, null, 15, 4),
  ('trattoria-pagi', 'Garlic Bread',            'Toasted with garlic butter',                'Sides',      70,  null, 6,  5),
  ('trattoria-pagi', 'House Iced Tea',          'Brewed and lightly sweet',                  'Drinks',     55,  null, 2,  6),

  ('grilliant', 'Chicken Shawarma Wrap',  'Garlic sauce, pickles and fries inside',    'Wraps',  89,  null, 7, 1),
  ('grilliant', 'Beef Overload Wrap',     'Double beef with cheese sauce',             'Wraps',  135, null, 8, 2),
  ('grilliant', 'Shawarma Rice Bowl',     'Java rice, chicken shawarma and veggies',   'Bowls',  119, null, 8, 3),
  ('grilliant', 'Shawarma Fries',         'Fries topped with beef and garlic sauce',   'Sides',  99,  null, 6, 4),
  ('grilliant', 'Extra Garlic Sauce',     'Our house white sauce',                     'Sides',  20,  null, 1, 5),
  ('grilliant', 'Cucumber Mint Cooler',   'Cold, fresh and not too sweet',             'Drinks', 55,  null, 2, 6)
) as m(slug, name, description, category, price, stock, prep, sort) on m.slug = s.slug
where not exists (select 1 from menu_items x where x.stall_id = s.id);

insert into services (stall_id, name, description, duration_minutes, price_cents, sort)
select s.id, v.name, v.description, v.minutes, v.price * 100, v.sort
from stalls s
join (values
  ('nailrina', 'Classic Manicure',   'Shape, cuticle care and regular polish', 45, 150, 1),
  ('nailrina', 'Classic Pedicure',   'Soak, scrub, shape and regular polish',  60, 200, 2),
  ('nailrina', 'Gel Polish',         'Long-lasting gel colour, hands',         60, 450, 3),
  ('nailrina', 'Nail Art Set',       'Gel base with hand-painted designs',     90, 550, 4),
  ('nailrina', 'Foot Spa',           'Soak, scrub, massage and mask',          45, 300, 5)
) as v(slug, name, description, minutes, price, sort) on v.slug = s.slug
where not exists (select 1 from services x where x.stall_id = s.id);
