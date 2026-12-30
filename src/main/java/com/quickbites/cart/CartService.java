package com.quickbites.cart;
import com.quickbites.catalog.FoodItem;
import com.quickbites.catalog.FoodVariant;
import com.quickbites.catalog.FoodVariantService;
import com.quickbites.identity.Customers;
import com.quickbites.shared.BadRequestException;
import com.quickbites.shared.ResourceNotFoundException;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CartService {
    private final CartRepository cartRepo;
    private final CartItemRepository cartItemRepo;
    private final Customers customers;
    private final FoodVariantService variants;

    public CartService(CartRepository cartRepo, CartItemRepository cartItemRepo,
                       Customers customers, FoodVariantService variants) {
        this.cartRepo = cartRepo;
        this.cartItemRepo = cartItemRepo;
        this.customers = customers;
        this.variants = variants;
    }

    private Cart createCartForUser(com.quickbites.identity.User owner) {
        Cart cart = new Cart();
        cart.setUser(owner);
        return cartRepo.save(cart);
    }

    public CartItemResponseDTO addItemToCart(AddToCartRequest request, String username) {
        var owner = customers.lock(username);
        FoodVariant variant = variants.require(request.getFoodVariantId());
        FoodItem food = variant.getFoodItem();
        if (!food.getId().equals(request.getFoodItemId())) {
            throw new BadRequestException("Variant does not belong to this food item.");
        }
        checkAvailable(food);
        Cart cart = cartRepo.findByUserUserName(username).orElseGet(() -> createCartForUser(owner));
        CartItem item = cartItemRepo.findByCartIdAndFoodItemIdAndVariantId(cart.getId(), food.getId(), variant.getId())
                .orElseGet(CartItem::new);
        int quantity = item.getQuantity() + request.getQuantity();
        if (quantity > 10) throw new BadRequestException("Maximum quantity per variant is 10.");
        item.setCart(cart);
        item.setFoodItem(food);
        item.setVariant(variant);
        item.setQuantity(quantity);
        return view(cartItemRepo.save(item));
    }

    static void checkAvailable(FoodItem food) {
        if (!food.getIsActive() || !food.getCategory().isActive()) {
            throw new BadRequestException("Food item is unavailable.");
        }
    }

    private CartItem owned(Long id, String username) {
        customers.lock(username);
        return cartItemRepo.findByIdAndCartUserUserName(id, username)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found."));
    }

    public CartItemResponseDTO updateCartItem(Long id, int quantity, String username) {
        CartItem item = owned(id, username);
        checkAvailable(item.getFoodItem());
        item.setQuantity(quantity);
        return view(item);
    }

    public void removeItem(Long id, String username) { cartItemRepo.delete(owned(id, username)); }

    public void clearCart(String username) {
        customers.lock(username);
        cartRepo.findByUserUserName(username).ifPresent(cart -> cartItemRepo.deleteByCartId(cart.getId()));
    }

    public record Line(long variantId, String food, String variant, int quantity, BigDecimal price) {}

    public List<Line> checkout(String username) {
        customers.lock(username);
        var cart = cartRepo.fetchCartWithItems(username).filter(c -> !c.getItem().isEmpty())
                .orElseThrow(() -> new BadRequestException("Cart is empty."));
        var lines = cart.getItem().stream().map(i -> {
            checkAvailable(i.getFoodItem());
            var variant = i.getVariant();
            return new Line(variant.getId(), i.getFoodItem().getName(), variant.getName(), i.getQuantity(), variant.getPrice());
        }).toList();
        cart.getItem().clear();
        return lines;
    }

    private CartItemResponseDTO view(CartItem item) {
        BigDecimal price = item.getVariant().getPrice();
        return new CartItemResponseDTO(item.getId(), item.getFoodItem().getName(), item.getVariant().getName(),
                price, item.getQuantity(), price.multiply(BigDecimal.valueOf(item.getQuantity())));
    }

    @Transactional(readOnly=true)
    public CartResponseDTO getCartWithTotal(String username) {
        List<CartItemResponseDTO> items = cartRepo.fetchCartWithItems(username).stream()
                .flatMap(cart -> cart.getItem().stream()).map(this::view).toList();
        BigDecimal total = items.stream().map(CartItemResponseDTO::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CartResponseDTO(items, total);
    }
}
