begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(16);

insert into auth.users (id, email) values
  ('11111111-1111-4111-8111-111111111111', 'invite-owner@example.test'),
  ('44444444-4444-4444-8444-444444444444', 'invite-guest@example.test');

insert into public.profiles (id, display_name)
values ('11111111-1111-4111-8111-111111111111', 'Ana');

insert into public.families (id, name, creator_id)
values ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', 'Casa', '11111111-1111-4111-8111-111111111111');

insert into public.family_members (id, family_id, user_id, role, status)
values (
  'c1111111-1111-4111-8111-111111111111',
  'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
  '11111111-1111-4111-8111-111111111111',
  'OWNER', 'ACTIVE'
);

insert into public.family_invites (id, family_id, code, expires_at, created_by, status, inviter_name)
values
  (
    'ab111111-1111-4111-8111-111111111111',
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    'Casa12', now() + interval '7 days',
    '11111111-1111-4111-8111-111111111111', 'PENDING', 'Ana'
  ),
  (
    'ab222222-2222-4222-8222-222222222222',
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    'Casa13', now() + interval '7 days',
    '11111111-1111-4111-8111-111111111111', 'PENDING', 'Ana'
  ),
  (
    'ab333333-3333-4333-8333-333333333333',
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    'Casa14', now() - interval '1 day',
    '11111111-1111-4111-8111-111111111111', 'PENDING', 'Ana'
  );

select has_function(
  'public', 'resolve_family_invite', array['text', 'text'],
  'resolve_family_invite exists'
);

select ok(
  has_function_privilege('authenticated', 'public.resolve_family_invite(text, text)', 'execute'),
  'authenticated can execute resolve_family_invite'
);

select ok(
  not has_function_privilege('anon', 'public.resolve_family_invite(text, text)', 'execute'),
  'anon cannot execute resolve_family_invite'
);

set local request.jwt.claims = '{"sub":"44444444-4444-4444-8444-444444444444","role":"authenticated"}';
set local role authenticated;

select is_empty(
  $$ select code from public.family_invites $$,
  'stranger cannot list invite codes'
);

select is(
  (select outcome from public.resolve_family_invite('Casa12', 'preview')),
  'OPEN',
  'preview opens a pending invite'
);

select is(
  (select family_name from public.resolve_family_invite('Casa12', 'preview')),
  'Casa',
  'preview returns the family name'
);

select is(
  (select inviter_name from public.resolve_family_invite('Casa12', 'preview')),
  'Ana',
  'preview returns the inviter name'
);

reset role;

select is(
  (select status from public.family_invites where code = 'Casa12'),
  'PENDING',
  'preview does not accept the invite'
);

set local request.jwt.claims = '{"sub":"44444444-4444-4444-8444-444444444444","role":"authenticated"}';
set local role authenticated;

select is(
  (select outcome from public.resolve_family_invite('Casa12', 'accept')),
  'ACCEPTED',
  'accept closes the invite after joining'
);

select is(
  (select outcome from public.resolve_family_invite('Casa12', 'accept')),
  'USED',
  'a used invite cannot be accepted again'
);

select is(
  (select count(*)::int from public.family_members where user_id = '44444444-4444-4444-8444-444444444444'),
  1,
  'accept creates one membership'
);

select is(
  (select outcome from public.resolve_family_invite('Casa13', 'decline')),
  'DECLINED',
  'decline closes the invite'
);

select is(
  (select count(*)::int from public.family_members where user_id = '44444444-4444-4444-8444-444444444444'),
  1,
  'decline does not add a member'
);

select is(
  (select outcome from public.resolve_family_invite('Casa14', 'accept')),
  'EXPIRED',
  'an expired invite is rejected'
);

select is(
  (select status from public.family_invites where code = 'Casa14'),
  'EXPIRED',
  'an expired invite is invalidated'
);

reset role;
set local role anon;

select throws_like(
  $$ select public.resolve_family_invite('Casa12', 'preview') $$,
  'permission denied%',
  'anon cannot call resolve_family_invite'
);

select * from finish();
rollback;
