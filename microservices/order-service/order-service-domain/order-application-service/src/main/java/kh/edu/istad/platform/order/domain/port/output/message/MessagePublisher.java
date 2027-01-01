package kh.edu.istad.platform.order.domain.port.output.message;

public interface MessagePublisher {
    void publish(String message);
}
