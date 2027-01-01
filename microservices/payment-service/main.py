from fastapi import Request, HTTPException, FastAPI
from fastapi.responses import JSONResponse
from fastapi.exception_handlers import http_exception_handler


from contextlib import asynccontextmanager
import os
from threading import Event, Thread
from services.receipts import relay


@asynccontextmanager
async def lifespan(app):
    from database.connection import Base, engine
    import models.payment  # noqa: F401
    Base.metadata.create_all(bind=engine)
    stop = Event()
    worker = None
    if os.getenv("PAYMENT_SANDBOX_EVENTS") == "1":
        if len(os.getenv("PAYMENT_EVENT_KEY","")) < 32 or not os.getenv("KAFKA_BOOTSTRAP_SERVERS"):
            raise RuntimeError("Missing payment event configuration")
        worker = Thread(target=relay, args=(stop,), daemon=True)
        worker.start()
    try:
        yield
    finally:
        stop.set()
        if worker:
            worker.join(timeout=5)


app = FastAPI(
    lifespan=lifespan,
    title="Bakong Payment API",
    version="1.0.0"
)

@app.exception_handler(HTTPException)
async def custom_exception_handler(
        request: Request,
        exc: HTTPException
):

    if (
            isinstance(exc.detail, dict)
            and "responseCode" in exc.detail
    ):
        return JSONResponse(
            status_code=exc.status_code,
            content=exc.detail,
            headers=exc.headers
        )

    return await http_exception_handler(request, exc)

from routers.bakong import router
from routers.stripe_api import router as stripe_router
from routers.store_checkout import router as store_checkout

app.include_router(router)
app.include_router(store_checkout)
app.include_router(stripe_router)

@app.get("/")
async def root():
    return {
        "message": "Bakong Payment API"
    }
