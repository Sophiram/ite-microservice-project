from database.connection import Base, engine
from models.payment import BakongQrSession, Payment, PaymentOutbox


def init_db():
    Base.metadata.create_all(bind=engine)
    print("Payment tables created successfully")


if __name__ == "__main__":
    init_db()