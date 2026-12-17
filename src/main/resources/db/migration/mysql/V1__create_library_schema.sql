create table books (
    id bigint auto_increment primary key,
    title varchar(255) not null,
    author varchar(255) not null,
    isbn varchar(255),
    available bit not null,
    constraint uk_books_isbn unique (isbn)
);

create table members (
    id bigint auto_increment primary key,
    name varchar(255) not null,
    email varchar(255) not null,
    constraint uk_members_email unique (email)
);

create table borrow_record (
    id bigint auto_increment primary key,
    book_id bigint not null,
    member_id bigint not null,
    borrow_date date not null,
    due_date date not null,
    return_date date,
    status varchar(16) not null,
    constraint fk_borrow_book foreign key (book_id) references books(id),
    constraint fk_borrow_member foreign key (member_id) references members(id),
    constraint ck_borrow_dates check (due_date >= borrow_date),
    constraint ck_borrow_status check (status in ('BORROWED', 'RETURNED', 'OVERDUE')),
    constraint ck_borrow_return check (
        (status = 'RETURNED' and return_date is not null)
        or (status <> 'RETURNED' and return_date is null)
    )
);

create index ix_borrow_book on borrow_record(book_id);
create index ix_borrow_member_id on borrow_record(member_id, id);
create index ix_borrow_status_due on borrow_record(status, due_date, id);
