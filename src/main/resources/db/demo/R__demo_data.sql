insert into category (slug, name) values
  ('kava', 'Káva'),
  ('vybaveni', 'Vybavení')
on conflict (slug) do nothing;

insert into product (slug, name, description, image_url, category_id, vat_rate, featured) values
  ('ethiopia-yirgacheffe', 'Ethiopia Yirgacheffe', 'Květinová, citrusová, světlé pražení.',
   '/img/ethiopia-yirgacheffe.jpg', (select id from category where slug = 'kava'), 12, true),
  ('brazil-cerrado', 'Brazil Cerrado', 'Čokoláda a ořechy, střední pražení.',
   '/img/brazil-cerrado.jpg', (select id from category where slug = 'kava'), 12, false),
  ('rucni-mlynek', 'Ruční mlýnek', 'Ruční mlýnek s kuželovými kameny.',
   '/img/rucni-mlynek.jpg', (select id from category where slug = 'vybaveni'), 21, false),
  ('konvicka-gooseneck', 'Konvička gooseneck', 'Konvička 0,8 l pro přelivovou kávu.',
   '/img/konvicka-gooseneck.jpg', (select id from category where slug = 'vybaveni'), 21, false)
on conflict (slug) do nothing;

insert into product_detail (product_id, position, label, value) values
  ((select id from product where slug = 'ethiopia-yirgacheffe'), 0, 'Původ',   'Etiopie, Yirgacheffe'),
  ((select id from product where slug = 'ethiopia-yirgacheffe'), 1, 'Chuť',    'květinová, citrusová'),
  ((select id from product where slug = 'ethiopia-yirgacheffe'), 2, 'Pražení', 'světlé'),
  ((select id from product where slug = 'brazil-cerrado'),       0, 'Původ',   'Brazílie, Cerrado'),
  ((select id from product where slug = 'brazil-cerrado'),       1, 'Chuť',    'čokoláda, ořechy'),
  ((select id from product where slug = 'brazil-cerrado'),       2, 'Pražení', 'střední'),
  ((select id from product where slug = 'rucni-mlynek'),         0, 'Mlecí kameny', 'kuželové'),
  ((select id from product where slug = 'konvicka-gooseneck'),   0, 'Objem',   '0,8 l'),
  ((select id from product where slug = 'konvicka-gooseneck'),   1, 'Určení',  'přelivová káva')
on conflict (product_id, position) do nothing;

insert into sku (product_id, code, name, price_gross_hal, net_grams, weight_grams, stock_on_hand) values
  ((select id from product where slug = 'ethiopia-yirgacheffe'), 'ETH-YIRG-250-BEANS',  '250 g, zrnková', 28900,  250,  270,  40),
  ((select id from product where slug = 'ethiopia-yirgacheffe'), 'ETH-YIRG-1000-BEANS', '1 kg, zrnková',  99900,  1000, 1050, 10),
  ((select id from product where slug = 'brazil-cerrado'),       'BRA-CERR-250-BEANS',  '250 g, zrnková', 24900,  250,  270,  5),
  ((select id from product where slug = 'brazil-cerrado'),       'BRA-CERR-250-GROUND', '250 g, mletá',   24900,  250,  270,  5),
  ((select id from product where slug = 'rucni-mlynek'),         'GRINDER-HAND',        'Standard',       189000, null, 650,  3),
  ((select id from product where slug = 'konvicka-gooseneck'),   'KETTLE-08',           '0,8 l',          129000, null, 900,  8)
on conflict (code) do nothing;

update category set heureka_category = 'Heureka.cz | Jídlo a nápoje | Káva a kávové kapsle | Káva | Zrnková káva' where slug = 'kava';
update product set heureka_category = 'Heureka.cz | Domácí a osobní spotřebiče | Kuchyňské spotřebiče | Příprava nápojů | Kávovary a příprava kávy | Mlýnky na kávu' where slug = 'rucni-mlynek';
update product set heureka_category = 'Heureka.cz | Domácí a osobní spotřebiče | Kuchyňské spotřebiče | Příprava nápojů | Konvice na vaření vody' where slug = 'konvicka-gooseneck';
