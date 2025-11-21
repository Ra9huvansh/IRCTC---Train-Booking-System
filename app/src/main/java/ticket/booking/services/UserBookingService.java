package ticket.booking.services;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import ticket.booking.entities.Ticket;
import ticket.booking.entities.User;
import ticket.booking.entities.Train;
import ticket.booking.services.TrainService;
import ticket.booking.util.UserServiceUtil;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.*;
import java.util.stream.Collectors;

public class UserBookingService {
    private User user;

    private List<User> userList;

    private final ObjectMapper objectMapper = new ObjectMapper(); // library to be used => jackson
    private static final String USERS_PATH = "app/src/main/java/ticket/booking/localDB/users.json";

    public UserBookingService(User user1) throws IOException {
        this.user = user1;
        this.userList = loadUsers();
    }

    public UserBookingService() throws IOException {
        this.userList = loadUsers();
    }

    public List<User> loadUsers() throws IOException {
        File users = new File(USERS_PATH);
        return objectMapper.readValue(users, new TypeReference<List<User>>() {});
    }

    public Boolean loginUser() {
        Optional<User> foundUser = userList.stream().filter(user1 -> {
            return user1.getName().equals(user.getName()) && UserServiceUtil.checkPassword(user.getPassword(), user1.getHashedPassword());
        }).findFirst();
        if(foundUser.isPresent()) {
            user = foundUser.get(); // update current user
            return true;
        }
        return false;
    }

    public Boolean signUp(User user1) {
        try{
            userList.add(user1);
            saveUserListToFile();
            return Boolean.TRUE;
        }catch (IOException ex){
            return Boolean.FALSE;
        }
    }

    private void saveUserListToFile() throws IOException {
        File usersFile = new File(USERS_PATH);
        objectMapper.writeValue(usersFile, userList);
    }
    // json --> Object (User) --> Deserialize
    // Object (User) --> json --> Serialize

    public void fetchBooking() {
        user.printTickets();
    }

    public Boolean cancelBooking(String ticketId) {
        // Step 1: Find the ticket in the current user's booked tickets
        // Step 1: Find the ticket in the current user's booked tickets
        List<Ticket> tickets = user.getTicketsBooked();
        Ticket ticketToCancel = tickets.stream()
                .filter(ticket -> ticket.getTicketId().equals(ticketId))
                .findFirst()
                .orElse(null);

        if (ticketToCancel == null) {
            return Boolean.FALSE; // Ticket not found
        }

        // Step 2: Remove ticket from user's list
        tickets.remove(ticketToCancel);

        try {
            // Step 3: Update the seat back to 0 in trains.json
            TrainService trainService = new TrainService();
            Optional<Train> trainOpt = trainService.getTrainById(ticketToCancel.getTrain().getTrainId());

            if (trainOpt.isPresent()) {
                Train train = trainOpt.get();
                List<List<Integer>> seats = train.getSeats();

                int row = ticketToCancel.getRowBooked();
                int col = ticketToCancel.getColBooked();

                seats.get(row).set(col, 0); // reset seat
                train.setSeats(seats);

                trainService.updateTrain(train);
            }

            // Step 4: Persist users.json after removing ticket
            userList = userList.stream()
                .map(u -> u.getUserId().equals(user.getUserId()) ? user : u)
                .collect(Collectors.toList());
            saveUserListToFile();
            return Boolean.TRUE;
        } catch (IOException e) {
            e.printStackTrace();
            return Boolean.FALSE;
        }
    }

    public List<Train> getTrains(String source, String destination) {
        try {
            TrainService trainService = new TrainService();
            return trainService.searchTrains(source, destination);
        }catch(IOException ex){
            return new ArrayList<>();
        }
    }

    public List<List<Integer>> fetchSeats(Train train){
        return train.getSeats();
    }

    public Boolean bookTrainSeat(Train train,String src, String dest, int row, int seat) {
        try{
            TrainService trainService = new TrainService();
            List<List<Integer>> seats = train.getSeats();
            if (row >= 0 && row < seats.size() && seat >= 0 && seat < seats.get(row).size()) {
                if (seats.get(row).get(seat) == 0) {
                    // 1) Mark seat as booked
                    seats.get(row).set(seat, 1);
                    train.setSeats(seats);
                    trainService.updateTrain(train);

                    // 2) Create a ticket for this booking
                    Ticket ticket = new Ticket(
                            UUID.randomUUID().toString(),   // unique ticketId
                            user.getUserId(),               // user who booked
                            src,     // or actual source
                            dest, // or actual dest
                            new Date().toString(),          // TODO: pass real travel date
                            train,                          // train reference
                            row, seat                       // seat indices
                    );

                    // 3) Save ticket inside user
                    user.getTicketsBooked().add(ticket);

                    // 4) Persist user.json
                    userList = userList.stream()
                        .map(u -> u.getUserId().equals(user.getUserId()) ? user : u)
                        .collect(Collectors.toList());
                    saveUserListToFile();

                    return Boolean.TRUE; // Booking successful
                } else {
                    return false; // Seat is already booked
                }
            } else {
                return false; // Invalid row or seat index
            }
        }catch (IOException ex){
            return Boolean.FALSE;
        }
    }

    public boolean isUserLoggedIn() {
        return user != null;
    }
}
